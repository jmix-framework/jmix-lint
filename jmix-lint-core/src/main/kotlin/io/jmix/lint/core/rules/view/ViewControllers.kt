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

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Problem
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.AnnotationInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.jmix.EntityLookup
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.FlowUiFeature
import io.jmix.lint.core.jmix.allAttributes
import io.jmix.lint.core.jmix.isViewOrFragment
import io.jmix.lint.core.jmix.propertyReferenceClass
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

    private val lazyTabs by lazy { FlowUiFeature.LAZY_TABS.isIn(context) }

    /** The descriptor of the controller; null if it names none, or the descriptor isn't a resource of the module. */
    fun descriptor(controller: ClassInfo): XmlDocument? = descriptorPath(controller)?.let(documents::get)

    /** The descriptor of the controller with those it extends; null if the controller's descriptor isn't found. */
    fun scope(controller: ClassInfo): DescriptorScope? = descriptor(controller)?.let(inheritance::scope)

    /** The descriptor with those it extends. */
    fun scope(document: XmlDocument): DescriptorScope = inheritance.scope(document)

    /** The module's view and fragment classes, abstract ones included, whose descriptor is [document]. */
    fun controllers(document: XmlDocument): List<ClassInfo> = controllersByDescriptor[document.file.resourcePath].orEmpty()

    /**
     * The problem of an element inside a lazy tab ([DescriptorElements.enclosingLazyTab]): [message] with the rule's
     * severity, or an `INFO` before Jmix 2.3, which loads every tab with the view ([FlowUiFeature.LAZY_TABS]).
     */
    fun lazyTabProblem(message: String): Problem =
        if (lazyTabs) Problem(message) else Problem(message, LAZY_TABS_IGNORED, Severity.INFO)

    /** All methods of the controller and its superclasses, the controller's first. */
    fun methods(controller: ClassInfo): List<MethodInfo> =
        (listOf(controller) + context.classes.superclasses(controller)).flatMap { it.methods }

    /**
     * [DescriptorElements.isMissingGridPart] for a grid of [scope], with the properties of the grid's entity: those of
     * the class of its data container, of the entity a nested container's property refers to, else of the entity its
     * `metaClass` names (Studio's entity attributes: fields and getters annotated with @JmixProperty, inherited ones
     * included). Not known for a container of key-value items, or an entity that isn't found.
     */
    fun isMissingGridPart(scope: DescriptorScope, component: XmlElement, part: String): Boolean =
        DescriptorElements.isMissingGridPart(component, part) { gridProperties(scope, component) }

    /** [DescriptorElements.partNames] of a component of [scope], with the properties of a grid's entity. */
    fun partNames(scope: DescriptorScope, component: XmlElement): List<String> =
        DescriptorElements.partNames(component) { gridProperties(scope, component) }

    private fun gridProperties(scope: DescriptorScope, grid: XmlElement): Set<String>? =
        gridEntity(scope, grid)?.let { entity -> context.classes.allAttributes(entity).map { it.name }.toSet() }

    private val entities by lazy { EntityLookup(context.classes) }

    private fun gridEntity(scope: DescriptorScope, grid: XmlElement): ClassInfo? {
        val containerId = grid.attribute(DATA_CONTAINER)?.takeIf { it.isNotBlank() }
            ?: return grid.attribute(META_CLASS)?.takeIf { it.isNotBlank() }?.let { entities.find(null, it) }
        val container = scope.dataElements().asSequence().flatMap { it.descendants() }
            .firstOrNull { it.attribute(DescriptorElements.ID) == containerId }
            ?: return null
        return containerEntity(container, 0)
    }

    private fun containerEntity(container: XmlElement, depth: Int): ClassInfo? {
        if (container.name !in CONTAINERS || depth > MAX_CONTAINER_NESTING) return null
        container.attribute(CLASS)?.takeIf { it.isNotBlank() }?.let { return entities.find(it, null) }
        val property = container.attribute(PROPERTY)?.takeIf { it.isNotBlank() } ?: return null
        val parent = container.parent ?: return null
        return containerEntity(parent, depth + 1)?.let { context.classes.propertyReferenceClass(it, property) }
    }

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
        val LAZY_TABS_IGNORED = "This Jmix loads every tab with the view: `lazy` takes effect since Jmix ${FlowUiFeature.LAZY_TABS.since}."

        /** Descriptors that Jmix generates from a view template (`ViewTemplateDescriptorRegistry.PATH_PREFIX`). */
        const val TEMPLATE_PREFIX = "view-template:"
        const val DATA_CONTAINER = "dataContainer"
        const val META_CLASS = "metaClass"
        const val CLASS = "class"
        const val PROPERTY = "property"

        /** Containers of entities: a key-value one has no entity. */
        val CONTAINERS = setOf("instance", "collection")
        const val MAX_CONTAINER_NESTING = 16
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
    /**
     * The names that a path such as `dataGrid.part` may give the component's parts by, those that
     * [isMissingGridPart] finds: the ids of its actions, the keys of its columns ([componentPart]) and the ids of the
     * elements inside it. For a grid whose `columns` have `includeAll`, also the [entityProperties] that `exclude`
     * doesn't name, and not a declared `column` without a `property`.
     */
    fun partNames(component: XmlElement, entityProperties: () -> Set<String>? = { null }): List<String> {
        val actions = component.children.filter { it.name == ACTIONS }.flatMap { it.children }.mapNotNull { it.attribute(ID) }
        val columnsElement = component.children.firstOrNull { it.name == COLUMNS }
        val includeAll = columnsElement?.attribute(INCLUDE_ALL).toBoolean()
        val declared = columnsElement?.children.orEmpty()
            .filterNot { includeAll && it.name == COLUMN && it.attribute(PROPERTY).isNullOrBlank() }
            .mapNotNull(::columnKey)
        val included = if (includeAll && isFlowElement(component) && component.name in GRIDS) {
            val excluded = columnsElement?.attribute(EXCLUDE).orEmpty().split(',').map { it.trim() }.toSet()
            entityProperties().orEmpty().filter { it !in excluded }
        } else {
            emptyList()
        }
        val inside = component.descendants().mapNotNull { it.attribute(ID) }.toList()
        return (actions + declared + included + inside).filter { it.isNotBlank() }.distinct()
    }

    fun componentAction(component: XmlElement, actionId: String): XmlElement? =
        component.children.firstOrNull { it.name == ACTIONS }?.children
            ?.firstOrNull { it.name == ACTION && it.attribute(ID) == actionId }

    /**
     * The part of the component that the [part] of an id such as `dataGrid.create` or `dataGrid.name` names: an
     * action of its `actions`, or a column of its `columns` by the key Jmix gives it (`AbstractGridLoader`: its `key`,
     * else its `property`; an `editorActionsColumn` without a key is `editorActionsColumn`), as the grid's
     * `getSubPart` finds it. A property path is in brackets, as in `dataGrid.[customer.name]`. With `includeAll`, a
     * `column` without a `property` isn't one: Jmix leaves it out (`loadColumnsByInclude`). Null for another part,
     * such as a tab, which isn't looked up.
     */
    fun componentPart(component: XmlElement, part: String): XmlElement? {
        val name = part.removeSurrounding("[", "]")
        componentAction(component, name)?.let { return it }
        val columns = component.children.firstOrNull { it.name == COLUMNS } ?: return null
        val includeAll = columns.attribute(INCLUDE_ALL).toBoolean()
        return columns.children.firstOrNull { column ->
            columnKey(column) == name && !(includeAll && column.name == COLUMN && column.attribute(PROPERTY).isNullOrBlank())
        }
    }

    /**
     * True if the [part] of an id such as `dataGrid.missing` isn't a part that Jmix finds in the grid [component]
     * (`AutowireUtils.findMethodTarget`): an action of its `actions`, a column by its key, or an element of its
     * context menu or its empty-state component by its id (`DataGrid.getSubPart`). Only for Jmix's `dataGrid` and
     * `treeDataGrid`; a part of another component isn't known to be missing, nor a path of more parts.
     *
     * When the grid's `columns` have `includeAll`, Jmix adds a column for each property of the grid's entity that
     * `exclude` doesn't name, by the property's name (`AbstractGridLoader.loadColumnsByInclude`). It takes the
     * properties of the container's fetch plan for a JPA entity: [entityProperties], the properties it may take, are
     * taken as columns, and every part is taken as found if they aren't known. A path in brackets is a column only if
     * the descriptor declares it: it is no property.
     */
    fun isMissingGridPart(component: XmlElement, part: String, entityProperties: () -> Set<String>?): Boolean {
        if (!isFlowElement(component) || component.name !in GRIDS) return false
        if ('.' in part && !(part.startsWith("[") && part.endsWith("]"))) return false
        if (componentPart(component, part) != null) return false
        val name = part.removeSurrounding("[", "]")
        if (component.descendants().any { it.attribute(ID) == name }) return false
        val columns = component.children.firstOrNull { it.name == COLUMNS }
        if (columns == null || !columns.attribute(INCLUDE_ALL).toBoolean()) return true
        val properties = entityProperties() ?: return false
        val excluded = columns.attribute(EXCLUDE).orEmpty().split(',').map { it.trim() }
        return name !in properties || name in excluded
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
    private const val EXCLUDE = "exclude"
    private const val COLUMN = "column"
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
