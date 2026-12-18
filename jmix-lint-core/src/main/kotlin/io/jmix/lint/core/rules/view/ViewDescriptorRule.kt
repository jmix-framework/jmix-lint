/*
 * Copyright 2026 Haulmont.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.Severity.ERROR
import io.jmix.lint.core.Severity.INFO
import io.jmix.lint.core.Severity.WARNING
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
import io.jmix.lint.core.rules.fetchplan.FetchPlanHints
import io.jmix.lint.core.rules.view.DescriptorElements.ID
import io.jmix.lint.core.rules.view.DescriptorElements.ancestors
import io.jmix.lint.core.rules.view.DescriptorElements.isFlowElement

/**
 * Part of Studio's `FlowViewDescriptorInspection`: the checks of Flow UI view, fragment and main view
 * descriptors that need no component metadata, and the children the UI kits allow a component.
 *
 * - Duplicate ids: among the components of a layout (component actions, grid columns, tabs, menu and drop-down
 *   items, generic filters and map layers have ids of their own and aren't counted), the data containers and
 *   loaders, the facets, the actions of one `actions` element and the tabs of one tab sheet. Inside a drop-down
 *   button, user menu, map or generic filter, ids repeated among siblings (Studio composes the ids there with
 *   those of their owners and compares the whole subtree).
 * - Properties of one fetch plan or property with the same name; columns of one grid with the same key,
 *   property or id.
 * - An editable column of a grid whose data container's loader is read-only.
 * - A card's `titleHeadingLevel` outside 1..6, and title and subtitle attributes or elements that a title or
 *   subtitle element or a header element overrides.
 * - More than one component in an `emptyStateComponent`, in a tab of a tab sheet (besides a tooltip) and in the
 *   content of a fragment; more than four in a `boardRow`.
 * - A URL query parameter whose component isn't found or isn't of the kind the parameter binds.
 * - A form layout's `labelsPosition="ASIDE"` with components not wrapped in a `formItem`, and auto-responsive
 *   attributes without `autoResponsive="true"`. Studio checks these for Jmix 2.1 and later only.
 * - An `id` that isn't a Java identifier.
 * - A collection loader without a query, a load delegate, `maxResults` or a pagination: it loads every
 *   instance of the entity. DTO entities without a data store aren't checked.
 * - An `itemsQuery` query without the `:searchString` parameter.
 * - A nested data container whose root container has no fetch plan, or whose property path the fetch plan
 *   doesn't load. Not if the root container's entity or the nested container's is a DTO entity; Studio
 *   checks those of a REST data store.
 * - A `detail_` action in a descriptor whose controllers aren't detail views.
 * - Children a component, element, facet or data component doesn't allow by the UI kits ([DescriptorStructure]):
 *   too many, too many of a tag, a class or an element limited to one, of a class it doesn't allow, and icon
 *   elements without one child. These are checked on the descriptor's own elements, as Studio checks them.
 *
 * Checks that need the descriptor's controller (load delegates, detail views) skip a descriptor whose
 * controller isn't found in the module.
 *
 * A descriptor that extends another is first merged into it, as Jmix merges them ([DescriptorScope]), and the
 * checks read the merged descriptor; a finding is reported only where the descriptor itself gives the attribute,
 * or the element, it is about. So a loader that the descriptor repeats only to change an attribute has the query
 * of the parent's, and an element of the parent that the descriptor repeats is reported in both. When one of
 * the descriptors it extends isn't found, an element may be one the descriptor repeats only in part, and the
 * checks that find something absent from it aren't made: a loader without a query, a nested container without
 * a fetch plan or whose path the fetch plan doesn't load, auto-responsive attributes without
 * `autoResponsive="true"`, and an `itemsQuery` whose query has no text. What the descriptors found have is
 * still checked.
 */
class ViewDescriptorRule : Rule {

    override val info = RuleInfo(
        id = "JmixFlowViewDescriptor",
        name = "View descriptor semantics",
        description = "Reports duplicate and invalid ids, collection loaders that load every instance, items " +
            "queries without :searchString, nested data containers the fetch plan doesn't load, detail " +
            "actions outside detail views, duplicate fetch plan properties and grid columns, editable columns " +
            "of read-only loaders, misused card, tab, form layout and board row content, and URL query " +
            "parameters bound to missing or wrong components, and children the UI kits don't allow a component, " +
            "in Flow UI descriptors. Number attributes, the data binding of form fields, icon sets and application " +
            "properties aren't checked.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val controllers = ViewControllers(context)
        val lookup = EntityLookup(context.classes)
        val fetchPlans = EntityFetchPlans(context, lookup)
        val structure = DescriptorStructure(ComponentLibrary(context), context.classes)
        return ViewDescriptors.of(context).flatMap { document ->
            Check(context, document, controllers, fetchPlans, controllers.scope(document)).run() +
                structureProblems(context, document, structure)
        }
    }

    /**
     * The children the component library allows ([DescriptorStructure]), of the elements of the descriptor itself, as
     * Studio checks them: not merged into the descriptors it extends.
     */
    private fun structureProblems(context: LintContext, document: XmlDocument, structure: DescriptorStructure): List<Finding> =
        DescriptorElements.all(document).flatMap { element -> structure.problems(element) }.map { (element, message) ->
            finding(
                message,
                context.locate(document.file, element, null),
                "${document.file.resourcePath}#${element.attribute(ID) ?: element.name}@${element.line}",
                severity = WARNING,
            )
        }.toList()

    private inner class Check(
        val context: LintContext,
        val document: XmlDocument,
        val viewControllers: ViewControllers,
        val fetchPlans: EntityFetchPlans,
        /** The descriptor merged into those it extends, which the checks read. */
        val scope: DescriptorScope,
    ) {
        private val findings = mutableListOf<Finding>()

        /** The module's controllers whose descriptor this is. */
        private val controllers: List<ClassInfo> = viewControllers.controllers(document)

        private fun componentIdHint(id: String): String? =
            TargetHints.missingId(viewControllers, scope, id, TargetHints.Kind.COMPONENT)

        fun run(): List<Finding> {
            for (element in scope.all()) {
                checkId(element)
                if (scope.complete) checkNestedContainer(element)
                checkDetailAction(element)
                if (element.namespace !in ViewDescriptors.ELEMENT_NAMESPACES) continue
                when (element.name) {
                    LAYOUT, APP_LAYOUT -> checkDuplicates(layoutComponents(element))
                    DATA, FACETS, ACTIONS -> checkDuplicates(element.descendants())
                    TAB_SHEET -> checkDuplicates(element.children.asSequence().filter { it.name == TAB })
                    LOADER -> if (scope.complete) checkEmptyCollectionLoader(element)
                    ITEMS_QUERY -> checkItemsQuery(element)
                    FETCH_PLAN, PROPERTIES, PROPERTY -> checkDuplicatedPropertyNames(element)
                    COLUMNS -> checkDuplicatedColumns(element)
                    COLUMN -> checkEditableColumn(element)
                    CARD -> checkCard(element)
                    EMPTY_STATE_COMPONENT -> checkSingleChild(element, tooltipAllowed = false)
                    TAB -> if (element.parent?.name == TAB_SHEET) checkSingleChild(element, tooltipAllowed = true)
                    CONTENT -> if (scope.root.name == FRAGMENT) checkFragmentContent(element)
                    URL_QUERY_PARAMETERS -> checkQueryParameters(element)
                    BOARD_ROW -> checkBoardRow(element)
                    DROPDOWN_BUTTON, USER_MENU, GEO_MAP -> element.descendants().forEach { checkDuplicates(it.children.asSequence()) }
                    GENERIC_FILTER -> (sequenceOf(element) + element.descendants()).forEach { checkDuplicates(it.children.asSequence()) }
                    FORM_LAYOUT -> checkFormLayout(element)
                }
            }
            return findings.distinctBy { it.location to it.message }
        }

        /** Properties of one fetch plan, property or `properties` element with the same name. */
        private fun checkDuplicatedPropertyNames(owner: XmlElement) {
            val seen = hashSetOf<String>()
            for (property in owner.children.filter { it.name == PROPERTY }) {
                val name = property.attribute(NAME)?.takeIf { it.isNotEmpty() } ?: continue
                // Jmix's FetchPlanLoader rejects a fetch plan that declares a property twice
                if (!seen.add(name)) report("Duplicated attribute \"$NAME = $name\"", property, NAME, if (owner.name == PROPERTIES) WARNING else ERROR)
            }
        }

        /** Columns of one grid with the same `key`, else `property`, else `id`. */
        private fun checkDuplicatedColumns(columns: XmlElement) {
            val seen = hashSetOf<String>()
            for (column in columns.children) {
                val attribute = listOf(KEY, PROPERTY).firstOrNull { column.hasAttribute(it) } ?: ID
                val value = column.attribute(attribute)?.takeIf { it.isNotEmpty() } ?: continue
                // Columns with the same key: Vaadin's Grid throws "Duplicate key for columns"
                if (!seen.add(value)) report("Duplicated column with id \"$value\"", column, attribute, if (attribute == ID) WARNING else ERROR)
            }
        }

        /** An editable column of a grid whose data container has a read-only loader. */
        private fun checkEditableColumn(column: XmlElement) {
            if (column.attribute(EDITABLE) != TRUE) return
            val containerId = column.parent?.parent?.attribute(DATA_CONTAINER) ?: return
            val container = scope.all().firstOrNull { element ->
                element.attribute(ID) == containerId && element.name in DATA_CONTAINERS && ancestors(element).any { it.name == DATA }
            } ?: return
            val loader = container.children.firstOrNull { it.name == LOADER } ?: return
            if (loader.attribute(READ_ONLY) == TRUE) {
                report(
                    "The corresponding data loader is read-only. Your changes will not be automatically saved on saving the DataContext",
                    column,
                    EDITABLE,
                    WARNING,
                )
            }
        }

        private fun checkCard(card: XmlElement) {
            card.attribute(TITLE_HEADING_LEVEL)?.toIntOrNull()?.let { level ->
                if (level !in 1..6) report("Values outside the range [1, 6] can cause accessibility issues", card, TITLE_HEADING_LEVEL, INFO)
            }
            val titleElement = card.children.firstOrNull { it.name == TITLE }
            val subtitleElement = card.children.firstOrNull { it.name == SUBTITLE }
            val header = card.children.firstOrNull { it.name == HEADER }
            for ((attribute, element) in listOf(TITLE to titleElement, SUBTITLE to subtitleElement)) {
                if (!card.attribute(attribute).isNullOrBlank() && element != null) {
                    report("Title and Subtitle attributes will be ignored when related elements are present", card, attribute, INFO)
                }
            }
            if (header != null && (titleElement != null || subtitleElement != null)) {
                val message = "Title and Subtitle elements and attributes will be ignored when Header element is present"
                listOfNotNull(titleElement, subtitleElement).forEach { report(message, it, null, INFO) }
                listOf(TITLE, SUBTITLE).filter { card.hasAttribute(it) }.forEach { report(message, card, it, INFO) }
            }
        }

        /** An element that holds one component, or for a tab of a tab sheet one component and a tooltip. */
        private fun checkSingleChild(element: XmlElement, tooltipAllowed: Boolean) {
            val children = element.children
            if (children.size <= 1) return
            val tooltips = children.count { it.name == TOOLTIP }
            val others = children.size - tooltips
            if (tooltipAllowed && tooltips < 2 && others < 2) return
            val message = if (tooltipAllowed) {
                "${element.name} can not contain more than 2 components (and one of them can only be a tooltip)"
            } else {
                "${element.name} can not contain more than 1 component"
            }
            report(message, element, null, WARNING)
        }

        private fun checkFragmentContent(content: XmlElement) {
            // FragmentLoader: "'content' must contain a single child element"
            if (content.children.size > 1) report("Fragment content can not have more than one child tag", content, null, ERROR)
        }

        /** The components that URL query parameters bind: present, and of a kind the parameter works with. */
        private fun checkQueryParameters(parameters: XmlElement) {
            for (parameter in parameters.children) {
                val componentId = parameter.attribute(COMPONENT) ?: continue
                val component = scope.byId(componentId)
                val valid = QUERY_PARAMETER_COMPONENTS[parameter.name]
                when {
                    // The facet's binders throw for a component that isn't found or of another kind
                    component == null -> if (scope.complete) {
                        report("Component with id \"$componentId\" not found", parameter, COMPONENT, ERROR, componentIdHint(componentId))
                    }
                    valid != null && component.name !in valid ->
                        report("Referenced component should be ${valid.joinToString(" or ") { "<$it>" }}", parameter, COMPONENT, ERROR)
                }
            }
        }

        private fun checkBoardRow(row: XmlElement) {
            if (row.children.size > 4) report("A \"${row.name}\" element cannot have more than 4 nested elements", row, null, WARNING)
        }

        private fun checkFormLayout(formLayout: XmlElement) {
            val asideSteps = formLayout.children.firstOrNull { it.name == RESPONSIVE_STEPS }
                ?.children.orEmpty()
                .any { it.name == RESPONSIVE_STEP && it.attribute(LABELS_POSITION) == ASIDE }
            if (formLayout.attribute(LABELS_POSITION) == ASIDE || asideSteps) {
                formLayout.children.filter { it.name !in FORM_LAYOUT_ELEMENTS }.forEach {
                    report("labelsPosition=\"ASIDE\" property has effect only for <formItem> child", it, null, INFO)
                }
            }
            // The parent's form layout, which may not be found, may have autoResponsive="true"
            if (formLayout.attribute(AUTO_RESPONSIVE).toBoolean() || !scope.complete) return
            AUTO_RESPONSIVE_ATTRIBUTES.filter { !formLayout.attribute(it).isNullOrBlank() }.forEach {
                report("$it only works when the $AUTO_RESPONSIVE attribute is true", formLayout, null, INFO)
            }
        }

        /**
         * Reports the element, or its attribute, where the descriptor itself gives it; not if only a parent does. The
         * severity is that of the check: [ERROR] where Jmix throws when it loads or uses the descriptor.
         */
        private fun report(message: String, element: XmlElement, attribute: String?, severity: Severity, hint: String? = null) {
            val own = scope.own(element, attribute) ?: return
            findings += finding(
                message,
                context.locate(document.file, own, attribute),
                "${document.file.resourcePath}#${own.attribute(ID) ?: own.name}@${own.line}",
                severity = severity,
                hint = hint,
            )
        }

        private fun checkId(element: XmlElement) {
            val id = element.attribute(ID)?.takeIf { it.isNotBlank() } ?: return
            if (!isJavaIdentifier(id)) report("\"$id\" is not valid Java identifier", element, ID, INFO)
        }

        private fun checkDuplicates(elements: Sequence<XmlElement>) {
            val seen = hashSetOf<String>()
            for (element in elements) {
                val id = element.attribute(ID)?.takeIf { it.isNotEmpty() } ?: continue
                if (!seen.add(id)) {
                    val first = elements.first { it.attribute(ID) == id }
                    val where = scope.own(first)?.let { "at line ${it.line}" } ?: "in the descriptor this one extends"
                    report("Duplicate id \"$id\"", element, ID, WARNING, "`<${first.name}>` $where has this id too.")
                }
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
                val paginated = scope.all()
                    .any { it.name in PAGINATIONS && it.attribute(DATA_LOADER) == loaderId }
                if (paginated) return
            }
            val entity = collection.attribute(CLASS)?.let(context.classes::find)
            if (entity != null && entity.isDtoEntity && entity.dataStoreName == null) return
            report("Empty collection loader will load all instances of the entity, which may affect performance", loader, null, WARNING)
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
            // A query without text has the text of the parent's, which may not be found
            if (query.text.isBlank() && !scope.complete) return
            val text = JPQL_STRING_LITERAL.replace(query.text.trim(), "")
            if (!SEARCH_STRING_PARAMETER.containsMatchIn(text)) {
                // DataLoaderSupport passes searchString: "Parameter 'searchString' is not used in the query"
                report("Query in itemsQuery must contain the :searchString parameter", query, null, ERROR)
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
                // Jmix loads the property lazily
                report(
                    "Nested data container declared without fetch plan",
                    container,
                    null,
                    WARNING,
                    "Give the data container `${root.attribute(ID)}` a fetch plan that includes `${path.joinToString(".")}`.",
                )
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
                    WARNING,
                    FetchPlanHints.addTo(path, fetchPlan, root.attribute(ID), inline = inline != null),
                )
            }
        }

        private fun checkDetailAction(action: XmlElement) {
            if (action.name != ACTION || action.parent?.name != ACTIONS) return
            if (action.attribute(TYPE)?.startsWith(DETAIL_ACTION_PREFIX) != true) return
            if (controllers.isEmpty() || controllers.any { context.classes.extends(it, FlowUi.STANDARD_DETAIL_VIEW) }) return
            // The action's target is a StandardDetailView: ClassCastException when it is performed
            report("Detail action can be placed only inside detail view", action, TYPE, ERROR)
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
        const val GEO_MAP = "geoMap"
        const val PROPERTIES = "properties"
        const val NAME = "name"
        const val KEY = "key"
        const val COLUMNS = "columns"
        const val COLUMN = "column"
        const val EDITABLE = "editable"
        const val READ_ONLY = "readOnly"
        const val DATA_CONTAINER = "dataContainer"
        const val TRUE = "true"
        const val CARD = "card"
        const val TITLE = "title"
        const val SUBTITLE = "subtitle"
        const val HEADER = "header"
        const val TITLE_HEADING_LEVEL = "titleHeadingLevel"
        const val EMPTY_STATE_COMPONENT = "emptyStateComponent"
        const val TOOLTIP = "tooltip"
        const val CONTENT = "content"
        const val FRAGMENT = "fragment"
        const val URL_QUERY_PARAMETERS = "urlQueryParameters"
        const val COMPONENT = "component"
        const val BOARD_ROW = "boardRow"
        const val DROPDOWN_BUTTON = "dropdownButton"
        const val USER_MENU = "userMenu"
        const val GENERIC_FILTER = "genericFilter"
        const val FORM_LAYOUT = "formLayout"
        const val RESPONSIVE_STEPS = "responsiveSteps"
        const val RESPONSIVE_STEP = "responsiveStep"
        const val LABELS_POSITION = "labelsPosition"
        const val ASIDE = "ASIDE"
        const val AUTO_RESPONSIVE = "autoResponsive"

        val DATA_CONTAINERS = setOf("instance", COLLECTION, "keyValueInstance", "keyValueCollection")
        val FORM_LAYOUT_ELEMENTS = setOf(RESPONSIVE_STEPS, RESPONSIVE_STEP, "formItem")
        val AUTO_RESPONSIVE_ATTRIBUTES = listOf(
            "autoRows", "expandFields", "expandColumns", "columnSpacing", "rowSpacing", "minColumns", "maxColumns",
            "columnWidth", "labelSpacing", "labelsAside",
        )

        /** The components a URL query parameter can bind (Studio's `getUrlQueryParameterValidComponentReferences`). */
        val QUERY_PARAMETER_COMPONENTS = mapOf(
            "dataGridFilter" to listOf("dataGrid", "treeDataGrid"),
            "groupDataGridFilter" to listOf("groupDataGrid"),
            "pagination" to listOf("simplePagination"),
            "propertyFilter" to listOf("propertyFilter"),
            "genericFilter" to listOf("genericFilter"),
            "calendarParameters" to listOf("calendar"),
        )

        val NESTED_CONTAINERS = setOf("instance", COLLECTION)
        val PAGINATIONS = setOf("pagination", "simplePagination")
        val TAB_OWNERS = setOf(TAB_SHEET, "tabs")
        val LOAD_DELEGATE_SUBJECTS = setOf("loadDelegate", "loadFromRepositoryDelegate")

        /** Elements whose ids, and those of the elements inside them, are composed with the id of their owner. */
        val OWN_ID_SUBTREES = setOf(COLUMNS, COLUMN, ACTIONS, ACTION, GENERIC_FILTER, "items", "item")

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
