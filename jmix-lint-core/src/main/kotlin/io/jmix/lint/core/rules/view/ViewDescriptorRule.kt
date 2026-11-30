package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.EntityLookup
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.dataStoreName
import io.jmix.lint.core.jmix.isDtoEntity
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.propertyReferenceClass
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.fetchplan.EntityFetchPlans
import io.jmix.lint.core.rules.view.DescriptorElements.ID
import io.jmix.lint.core.rules.view.DescriptorElements.ancestors
import io.jmix.lint.core.rules.view.DescriptorElements.isFlowElement

/**
 * Part of Studio's `FlowViewDescriptorInspection`: the checks of Flow UI view, fragment and main view
 * descriptors that need no component metadata.
 *
 * - Duplicate ids: among the components of a layout (component actions, grid columns, tabs, menu and drop-down
 *   items, generic filters and map layers have ids of their own and aren't counted), the data containers and
 *   loaders, the facets, the actions of one `actions` element and the tabs of one tab sheet.
 * - An `id` that isn't a Java identifier.
 * - A collection loader without a query, a load delegate, `maxResults` or a pagination: it loads every
 *   instance of the entity. DTO entities without a data store aren't checked.
 * - An `itemsQuery` query without the `:searchString` parameter.
 * - A nested data container whose root container has no fetch plan, or whose property path the fetch plan
 *   doesn't load. Not if the root container's entity or the nested container's is a DTO entity; Studio
 *   checks those of a REST data store.
 * - A `detail_` action in a descriptor whose controllers aren't detail views.
 *
 * Checks that need the descriptor's controller (load delegates, detail views) skip a descriptor whose
 * controller isn't found in the module.
 */
class ViewDescriptorRule : Rule {

    override val info = RuleInfo(
        id = "JmixFlowViewDescriptor",
        name = "View descriptor semantics",
        description = "Reports duplicate and invalid ids, collection loaders that load every instance, items " +
            "queries without :searchString, nested data containers the fetch plan doesn't load, and detail " +
            "actions outside detail views in Flow UI descriptors. Only these checks of the Studio inspection " +
            "are implemented.",
    )

    override fun check(context: LintContext): List<Finding> {
        val controllers = ViewControllers(context)
        val lookup = EntityLookup(context.classes)
        val fetchPlans = EntityFetchPlans(context, lookup)
        return ViewDescriptors.of(context).flatMap { document ->
            Check(context, document, controllers.controllers(document), fetchPlans).run()
        }
    }

    private inner class Check(
        val context: LintContext,
        val document: XmlDocument,
        val controllers: List<ClassInfo>,
        val fetchPlans: EntityFetchPlans,
    ) {
        private val findings = mutableListOf<Finding>()

        fun run(): List<Finding> {
            for (element in DescriptorElements.all(document)) {
                checkId(element)
                checkNestedContainer(element)
                checkDetailAction(element)
                if (!isFlowElement(element)) continue
                when (element.name) {
                    LAYOUT, APP_LAYOUT -> checkDuplicates(layoutComponents(element))
                    DATA, FACETS, ACTIONS -> checkDuplicates(element.descendants())
                    TAB_SHEET -> checkDuplicates(element.children.asSequence().filter { it.name == TAB })
                    LOADER -> checkEmptyCollectionLoader(element)
                    ITEMS_QUERY -> checkItemsQuery(element)
                }
            }
            return findings.distinctBy { it.location to it.message }
        }

        private fun report(message: String, element: XmlElement, attribute: String?) {
            findings += finding(
                message,
                context.locate(document.file, element, attribute),
                "${document.file.resourcePath}#${element.attribute(ID) ?: element.name}@${element.line}",
            )
        }

        private fun checkId(element: XmlElement) {
            val id = element.attribute(ID)?.takeIf { it.isNotBlank() } ?: return
            if (!isJavaIdentifier(id)) report("\"$id\" is not valid Java identifier", element, ID)
        }

        private fun checkDuplicates(elements: Sequence<XmlElement>) {
            val seen = hashSetOf<String>()
            for (element in elements) {
                val id = element.attribute(ID)?.takeIf { it.isNotEmpty() } ?: continue
                if (!seen.add(id)) report("Duplicate id \"$id\"", element, ID)
            }
        }

        /** The components of a layout whose ids are plain, not composed with the id of the component they belong to. */
        private fun layoutComponents(layout: XmlElement): Sequence<XmlElement> =
            layout.children.asSequence().flatMap { child ->
                when {
                    child.namespace == MAPS_NAMESPACE || child.name in OWN_ID_SUBTREES -> emptySequence()
                    child.name == TAB && child.parent?.name in TAB_OWNERS -> layoutComponents(child)
                    else -> sequenceOf(child) + layoutComponents(child)
                }
            }

        private fun checkEmptyCollectionLoader(loader: XmlElement) {
            val collection = loader.parent ?: return
            if (collection.name != COLLECTION || collection.hasAttribute(PROPERTY) || isProvided(loader)) return
            if (loader.children.any { it.name == QUERY && it.text.isNotBlank() }) return
            if ((loader.attribute(MAX_RESULTS)?.toIntOrNull() ?: 0) > 0) return
            val loaderId = loader.attribute(ID)
            if (loaderId != null) {
                if (controllers.isEmpty() || controllers.any { hasLoadDelegate(it, loaderId) }) return
                val paginated = DescriptorElements.all(document)
                    .any { it.name in PAGINATIONS && it.attribute(DATA_LOADER) == loaderId }
                if (paginated) return
            }
            val entity = collection.attribute(CLASS)?.let(context.classes::find)
            if (entity != null && entity.isDtoEntity && entity.dataStoreName == null) return
            report("Empty collection loader will load all instances of the entity, which may affect performance", loader, null)
        }

        /** An `@Install` method for the loader's load delegate in the controller or a superclass. */
        private fun hasLoadDelegate(controller: ClassInfo, loaderId: String): Boolean =
            (listOf(controller) + context.classes.superclasses(controller)).flatMap { it.methods }.any { method ->
                val install = method.annotation(FlowUi.INSTALL) ?: return@any false
                val subject = install.string(SUBJECT)
                install.string(TO) == loaderId && (subject.isNullOrBlank() || subject in LOAD_DELEGATE_SUBJECTS)
            }

        private fun checkItemsQuery(itemsQuery: XmlElement) {
            val query = itemsQuery.children.firstOrNull { it.name == QUERY } ?: return
            val text = JPQL_STRING_LITERAL.replace(query.text.trim(), "")
            if (!SEARCH_STRING_PARAMETER.containsMatchIn(text)) {
                report("Query in itemsQuery must contain the :searchString parameter", query, null)
            }
        }

        private fun checkNestedContainer(container: XmlElement) {
            if (container.name !in NESTED_CONTAINERS || !isFlowElement(container)) return
            val chain = (sequenceOf(container) + ancestors(container)).takeWhile { it.name in NESTED_CONTAINERS }.toList()
            if (chain.size < 2 || chain.any { it.hasAttribute(PROVIDED_ATTRIBUTE) && it.attribute(PROVIDED_ATTRIBUTE).toBoolean() }) return
            if (chain.last().parent?.name != DATA) return
            if (container.hasAttribute(FETCH_PLAN) || container.children.any { it.name == FETCH_PLAN }) return
            val path = chain.dropLast(1).reversed().map { it.attribute(PROPERTY)?.takeIf { name -> name.isNotBlank() } ?: return }
            val root = chain.last()
            val rootEntity = root.attribute(CLASS)?.let(context.classes::find)?.takeIf { it.isJmixEntity } ?: return
            var entity: ClassInfo = rootEntity
            for (name in path) {
                entity = context.classes.propertyReferenceClass(entity, name) ?: return
            }
            // The application's code loads a DTO entity, so no fetch plan is involved
            if (rootEntity.isDtoEntity || entity.isDtoEntity) return
            val inline = root.children.firstOrNull { it.name == FETCH_PLAN }
            val fetchPlanName = root.attribute(FETCH_PLAN)?.takeIf { it.isNotBlank() }
            if (inline == null && fetchPlanName == null) {
                report("Nested data container declared without fetch plan", container, null)
                return
            }
            val fetchPlan = if (inline != null) {
                fetchPlans.inline(rootEntity, inline)
            } else {
                fetchPlans.byName(rootEntity, fetchPlanName!!).lastOrNull() ?: return
            }
            if (!fetchPlans.includesPath(fetchPlan, path)) {
                report(
                    "Nested data container references property \"${path.joinToString(".")}\", but the property is " +
                        "not included in the fetch plan",
                    container,
                    null,
                )
            }
        }

        private fun checkDetailAction(action: XmlElement) {
            if (action.name != ACTION || action.parent?.name != ACTIONS) return
            if (action.attribute(TYPE)?.startsWith(DETAIL_ACTION_PREFIX) != true) return
            if (controllers.isEmpty() || controllers.any { context.classes.extends(it, FlowUi.STANDARD_DETAIL_VIEW) }) return
            report("Detail action can be placed only inside detail view", action, TYPE)
        }

        /** Provided by the host: `provided="true"` on the element or a data component it is nested in. */
        private fun isProvided(element: XmlElement): Boolean =
            (sequenceOf(element) + ancestors(element)).takeWhile { it.name != DATA }
                .any { it.attribute(PROVIDED_ATTRIBUTE).toBoolean() }
    }

    private companion object {
        const val LAYOUT = "layout"
        const val APP_LAYOUT = "appLayout"
        const val DATA = "data"
        const val FACETS = "facets"
        const val ACTIONS = "actions"
        const val ACTION = "action"
        const val TAB_SHEET = "tabSheet"
        const val TAB = "tab"
        const val LOADER = "loader"
        const val COLLECTION = "collection"
        const val QUERY = "query"
        const val ITEMS_QUERY = "itemsQuery"
        const val FETCH_PLAN = "fetchPlan"
        const val PROPERTY = "property"
        const val CLASS = "class"
        const val TYPE = "type"
        const val MAX_RESULTS = "maxResults"
        const val DATA_LOADER = "dataLoader"
        const val PROVIDED_ATTRIBUTE = "provided"
        const val TO = "to"
        const val SUBJECT = "subject"
        const val DETAIL_ACTION_PREFIX = "detail_"
        const val MAPS_NAMESPACE = "http://jmix.io/schema/maps/ui"

        val NESTED_CONTAINERS = setOf("instance", COLLECTION)
        val PAGINATIONS = setOf("pagination", "simplePagination")
        val TAB_OWNERS = setOf(TAB_SHEET, "tabs")
        val LOAD_DELEGATE_SUBJECTS = setOf("loadDelegate", "loadFromRepositoryDelegate")

        /** Elements whose ids, and those of the elements inside them, are composed with the id of their owner. */
        val OWN_ID_SUBTREES = setOf("columns", "column", ACTIONS, ACTION, "genericFilter", "items", "item")

        val JPQL_STRING_LITERAL = Regex("""'(?:''|[^'])*'""")
        val SEARCH_STRING_PARAMETER = Regex(""":searchString(?![A-Za-z0-9_$])""")

        val JAVA_KEYWORDS = setOf(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
            "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto", "if",
            "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "package", "private",
            "protected", "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false", "null", "_",
        )

        /** A Java identifier that isn't a keyword or literal, as IntelliJ's `PsiNameHelper.isIdentifier` checks it. */
        fun isJavaIdentifier(text: String): Boolean =
            text.isNotEmpty() && Character.isJavaIdentifierStart(text[0]) &&
                text.all { Character.isJavaIdentifierPart(it) } && text !in JAVA_KEYWORDS
    }
}
