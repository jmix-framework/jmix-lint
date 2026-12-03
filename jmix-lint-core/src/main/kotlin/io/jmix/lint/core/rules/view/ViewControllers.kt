package io.jmix.lint.core.rules.view

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.bytecode.AnnotationInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.isViewOrFragment
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement

/**
 * Flow UI controllers of the module and their descriptors. A controller's descriptor is the value (else the
 * path) of `@ViewDescriptor` or `@FragmentDescriptor` of the class or a superclass, relative to the package of
 * the class unless it starts with `/`, as Jmix resolves it (`ViewDescriptorUtils.resolveTemplatePath`,
 * `FragmentUtils.resolveDescriptorPath`). Only descriptors among the module's resources are found.
 */
internal class ViewControllers(private val context: LintContext) {

    private val documents: Map<String, XmlDocument> by lazy {
        ViewDescriptors.of(context).groupBy { it.file.resourcePath }.mapValues { it.value.first() }
    }

    private val controllersByDescriptor: Map<String, List<ClassInfo>> by lazy {
        context.classes.projectClasses
            .filter { context.classes.isViewOrFragment(it) }
            .mapNotNull { controller -> descriptor(controller)?.let { it.file.resourcePath to controller } }
            .groupBy({ it.first }, { it.second })
    }

    private val inheritance by lazy { DescriptorInheritance(context) }

    /** The descriptor of the controller; null if it names none, or the descriptor isn't a resource of the module. */
    fun descriptor(controller: ClassInfo): XmlDocument? = descriptorPath(controller)?.let(documents::get)

    /** The descriptor of the controller with those it extends; null if the controller's descriptor isn't found. */
    fun scope(controller: ClassInfo): DescriptorScope? = descriptor(controller)?.let(inheritance::scope)

    /** The descriptor with those it extends. */
    fun scope(document: XmlDocument): DescriptorScope = inheritance.scope(document)

    /** The module's view and fragment classes, abstract ones included, whose descriptor is [document]. */
    fun controllers(document: XmlDocument): List<ClassInfo> = controllersByDescriptor[document.file.resourcePath].orEmpty()

    /** All methods of the controller and its superclasses, the controller's first. */
    fun methods(controller: ClassInfo): List<MethodInfo> =
        (listOf(controller) + context.classes.superclasses(controller)).flatMap { it.methods }

    /** The resource path of the controller's descriptor, without a leading `/`; null if it names none. */
    private fun descriptorPath(controller: ClassInfo): String? {
        val annotation = (listOf(controller) + context.classes.superclasses(controller))
            .firstNotNullOfOrNull { it.annotation(FlowUi.VIEW_DESCRIPTOR, FlowUi.FRAGMENT_DESCRIPTOR) }
            ?: return null
        val template = annotation.string("value")?.takeIf { it.isNotEmpty() }
            ?: annotation.string("path")?.takeIf { it.isNotEmpty() }
            ?: return null
        if (template.startsWith(TEMPLATE_PREFIX)) return null
        if (template.startsWith("/")) return template.removePrefix("/")
        val packageDir = controller.packageName.replace('.', '/')
        return if (packageDir.isEmpty()) template else "$packageDir/$template"
    }

    private companion object {
        /** Descriptors that Jmix generates from a view template (`ViewTemplateDescriptorRegistry.PATH_PREFIX`). */
        const val TEMPLATE_PREFIX = "view-template:"
    }
}

/** Elements of a view descriptor. */
internal object DescriptorElements {
    const val ID = "id"

    /** The root element and all elements below it, in document order. */
    fun all(document: XmlDocument): Sequence<XmlElement> = sequenceOf(document.root) + document.root.descendants()

    /** The first element whose `id` is [id]. */
    fun byId(document: XmlDocument, id: String): XmlElement? = all(document).firstOrNull { it.attribute(ID) == id }

    /** The element's ancestors, the parent first. */
    fun ancestors(element: XmlElement): Sequence<XmlElement> = generateSequence(element.parent) { it.parent }

    /** The action with the id in the `actions` of the component, as an id such as `dataGrid.create` names it. */
    fun componentAction(component: XmlElement, actionId: String): XmlElement? =
        component.children.firstOrNull { it.name == ACTIONS }?.children
            ?.firstOrNull { it.name == ACTION && it.attribute(ID) == actionId }

    /**
     * The part of the component that the [part] of an id such as `dataGrid.create` or `dataGrid.name` names: an
     * action of its `actions`, or a column of its `columns` by the key Jmix gives it (`AbstractGridLoader`: its `key`,
     * else its `property`; an `editorActionsColumn` without a key is `editorActionsColumn`), as the grid's
     * `getSubPart` finds it. A property path is in brackets, as in `dataGrid.[customer.name]`. Null for another part,
     * such as a tab, which isn't looked up.
     */
    fun componentPart(component: XmlElement, part: String): XmlElement? {
        val name = part.removeSurrounding("[", "]")
        componentAction(component, name)?.let { return it }
        return component.children.firstOrNull { it.name == COLUMNS }?.children?.firstOrNull { columnKey(it) == name }
    }

    /**
     * True if the [part] of an id such as `dataGrid.missing` isn't a part that Jmix finds in the grid [component]
     * (`AutowireUtils.findMethodTarget`): an action of its `actions`, a column by its key, or an element of its
     * context menu or its empty-state component by its id (`DataGrid.getSubPart`). Only for Jmix's `dataGrid` and
     * `treeDataGrid`, whose parts are all in the descriptor unless their `columns` have `includeAll`, with which Jmix
     * adds a column for each property (`AbstractGridLoader`); a part of another component isn't known to be missing,
     * nor a path of more parts.
     */
    fun isMissingGridPart(component: XmlElement, part: String): Boolean {
        if (!isFlowElement(component) || component.name !in GRIDS) return false
        if ('.' in part && !(part.startsWith("[") && part.endsWith("]"))) return false
        if (component.children.any { it.name == COLUMNS && it.attribute(INCLUDE_ALL).toBoolean() }) return false
        if (componentPart(component, part) != null) return false
        val name = part.removeSurrounding("[", "]")
        return component.descendants().none { it.attribute(ID) == name }
    }

    private fun columnKey(column: XmlElement): String? =
        column.attribute(KEY)?.takeIf { it.isNotBlank() }
            ?: if (column.name == EDITOR_ACTIONS_COLUMN) EDITOR_ACTIONS_COLUMN else column.attribute(PROPERTY)

    /** An element of Jmix's own view, fragment or main view schema, not of an add-on's. */
    fun isFlowElement(element: XmlElement): Boolean = element.namespace in ViewDescriptors.NAMESPACES

    /**
     * The lazy tab the element is inside, if any: a tab of a tab sheet with `lazy="true"`, other than its first,
     * which Jmix loads eagerly whatever its `lazy` says (`TabSheetLoader`). The tabs of `tabs` aren't lazy.
     */
    fun enclosingLazyTab(element: XmlElement): XmlElement? =
        ancestors(element).firstOrNull { tab ->
            val tabSheet = tab.parent
            tab.name == TAB && tabSheet?.name == TAB_SHEET && tab.attribute(LAZY).toBoolean() &&
                tabSheet.children.firstOrNull { it.name == TAB } !== tab
        }

    private const val ACTIONS = "actions"
    private const val ACTION = "action"
    private const val COLUMNS = "columns"
    private const val INCLUDE_ALL = "includeAll"
    private val GRIDS = setOf("dataGrid", "treeDataGrid")
    private const val KEY = "key"
    private const val PROPERTY = "property"
    private const val EDITOR_ACTIONS_COLUMN = "editorActionsColumn"
    private const val TAB = "tab"
    private const val TAB_SHEET = "tabSheet"
    private const val LAZY = "lazy"
}

/**
 * A `@Subscribe` annotation: the id of its target, `value` else `id` as Jmix reads it
 * (`ViewDescriptorUtils.getInferredSubscribeId`), its target type and whether the target is required.
 */
internal class Subscription(annotation: AnnotationInfo) {
    val id: String? = (annotation.string("value")?.takeIf { it.isNotEmpty() } ?: annotation.string("id"))
        ?.takeIf { it.isNotBlank() }

    /** `COMPONENT`, `CONTROLLER`, `DATA_LOADER` and so on; `COMPONENT` without an id means the controller. */
    val target: String = annotation.enumConstant("target") ?: COMPONENT

    val required: Boolean = annotation.boolean("required") ?: true

    /** The event's subject, which tells apart two events of one type; null if blank. */
    val subject: String? = annotation.string("subject")?.takeIf { it.isNotBlank() }

    /** The target is an element of the descriptor: a component, a data container or a data loader. */
    val isDescriptorBased: Boolean
        get() = id != null && target in DESCRIPTOR_TARGETS

    companion object {
        const val COMPONENT = "COMPONENT"
        internal val DESCRIPTOR_TARGETS = setOf(COMPONENT, "DATA_CONTAINER", "DATA_LOADER")
    }
}

/**
 * An `@Install` annotation: the id of its target, `to` without a `.@` part as Studio reads it (blank means the
 * controller, whose own delegates are installed then), its target type and whether the target is required.
 */
internal class Installation(annotation: AnnotationInfo) {
    /** The `to` path, such as `dataGrid` or `dataGrid.@editor`. */
    val to: String = annotation.string("to").orEmpty()

    val id: String? = to.substringBefore(".@").takeIf { it.isNotBlank() }

    /** What a path such as `dataGrid.@editor` names after `.@`; null without one. */
    val pathPart: String? = to.substringAfter(".@", "").takeIf { ".@" in to }

    /** The delegate's subject; null if blank. */
    val subject: String? = annotation.string("subject")?.takeIf { it.isNotBlank() }

    val target: String = annotation.enumConstant("target") ?: Subscription.COMPONENT

    val required: Boolean = annotation.boolean("required") ?: true

    /** The target is an element of the descriptor: a component, a data container or a data loader. */
    val isDescriptorBased: Boolean
        get() = id != null && target in Subscription.DESCRIPTOR_TARGETS
}
