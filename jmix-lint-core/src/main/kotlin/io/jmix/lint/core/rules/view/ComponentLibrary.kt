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
import io.jmix.lint.core.bytecode.AnnotationInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.StudioMeta
import io.jmix.lint.core.jmix.scopeClasses
import io.jmix.lint.core.resource.XmlElement
import java.util.IdentityHashMap

/**
 * Studio's `FlowComponentLibrary` for Flow UI descriptors, read, as Studio reads it, from the metadata of the UI kits:
 * the methods of interfaces annotated `@StudioUiKit` in `jmix-flowui-kit`, in the add-ons' kits and in the module,
 * each annotated with `@StudioComponent`, `@StudioElement`, `@StudioElementsGroup`, `@StudioAction`,
 * `@StudioActionsGroup`, `@StudioDataComponent` or `@StudioFacet`. A member the annotation doesn't set has the
 * default its declaration gives ([io.jmix.lint.core.bytecode.ProjectClasses.withDefaults]), as for Studio's PSI.
 * Without the kits on the classpath nothing is known and the checks that need it are skipped.
 *
 * A component, element, facet or data component has the elements, element groups and the actions group whose
 * `target` its class is, or extends, or names it by `tag:` or `identifier:`, and whose `unsupportedTarget` doesn't
 * (Studio's `getComponentElements`, `getComponentElementsGroups`, `getComponentActionsGroup`); of several with one
 * name the one meant for it (`filterOverriddenDescriptions`). A group has the elements, or actions, whose class
 * extends its `elementClassFqn` or `actionClassFqn`, unless excluded, and in a component those whose
 * `unsupportedTarget` the component isn't. Before Jmix 2.7 a `properties` group doesn't target every component
 * (Studio's `adjustTarget`).
 *
 * An element is looked up as Studio's `getDescription` does:
 * - a component, facet, data component or the `data` and `facets` elements by its name and namespace (Jmix's own
 *   view, fragment and main view namespaces if the kit names none), except for the names that elements share with
 *   components (`collection`, `instance`, `component`, `icon` and others), which are looked up as elements first;
 * - else among the elements, groups and actions of the element around it, looked up the same way up to two levels
 *   (three in the maps namespace or inside an `icon`), else a group by its name;
 * - an `actions` element of a view, fragment or main view is the actions group that targets its controller class.
 *
 * An `action` of an `actions` element is the action with its `type`, the base action without one, as Jmix creates it.
 * A kit that needs an add-on (`requiredDependencies`) isn't left out: the classes it names are only found if the
 * add-on is on the classpath.
 *
 * The actions of the module and its classpath outside Jmix (`@ActionType` classes that extend `BaseAction`) are added,
 * as Studio's `FlowActionUtils.findCustomActions` adds those whose type the kits don't describe. One with the type of
 * a described action replaces it, as in Jmix, whose `ActionsImpl` lets the application's actions override the
 * standard ones; with two classes of one type the action isn't known.
 */
internal class ComponentLibrary(private val context: LintContext) {

    enum class Kind { COMPONENT, FACET, DATA_COMPONENT, ELEMENT, ACTION, ELEMENTS_GROUP, ACTIONS_GROUP, PREDEFINED }

    /** How many children of a tag or class a component allows (`@StudioAvailableChildrenInfo`). */
    class ChildInfo(val qualifiedName: String, val maxCount: Long, val enableInspection: Boolean)

    class AvailableChildren(val tags: List<ChildInfo>, val classes: List<ChildInfo>, val totalChildrenCount: Long) {
        val isEmpty: Boolean get() = tags.isEmpty() && classes.isEmpty()

        companion object {
            val EMPTY = AvailableChildren(emptyList(), emptyList(), Long.MAX_VALUE)
        }
    }

    /**
     * What a kit's method describes: its XML element (`action` for an action), namespace and its alias, class, the
     * classes of the elements it can be inside, the action type, the attributes that name the class Jmix creates
     * instead (`useAsInjectionType`, as the `class` of a `fragment`), and what its children may be. A group also has
     * the class its elements or actions extend and those it excludes; in a component, its [members] there.
     */
    class Description(
        val kind: Kind,
        val xmlElement: String?,
        val xmlns: String?,
        val classFqn: String?,
        val target: List<String>,
        val unsupportedTarget: List<String>,
        val type: String?,
        val injectionTypeAttributes: List<String>,
        val xmlnsAlias: String? = null,
        val identifier: String? = null,
        val memberClassFqn: String? = null,
        val unlimitedCount: Boolean = true,
        val availableChildren: AvailableChildren = AvailableChildren.EMPTY,
        val excludedTags: List<String> = emptyList(),
        val excludedClasses: List<String> = emptyList(),
        val members: List<Description>? = null,
    ) {
        /** A component, element, facet, data component or a predefined element (Studio's `FlowComponentsContainerDescription`). */
        val isContainer: Boolean get() = kind in CONTAINER_KINDS

        val xmlNameWithAlias: String? get() = xmlElement?.let { if (xmlnsAlias.isNullOrBlank()) it else "$xmlnsAlias:$it" }

        val identifierWithPrefix: String?
            get() = identifier?.takeIf { it.isNotBlank() && kind in IDENTIFIED_KINDS }?.let { IDENTIFIER_PREFIX + it }

        /** Studio's `hasEquivalentTag`: the element's name, in the namespace of the description. */
        fun hasEquivalentTag(element: XmlElement): Boolean = xmlElement == element.name && hasNamespace(element.namespace)

        /** Studio's `hasNamespace`: no namespace in the kit is Jmix's own view, fragment and main view namespaces. */
        fun hasNamespace(namespace: String?): Boolean {
            val own = xmlns?.takeIf { it.isNotBlank() }
            val other = namespace?.takeIf { it.isNotBlank() }
            return own == other || (own == null && other in ViewDescriptors.NAMESPACES) || (other == null && own in ViewDescriptors.NAMESPACES)
        }

        fun withMembers(members: List<Description>): Description = Description(
            kind, xmlElement, xmlns, classFqn, target, unsupportedTarget, type, injectionTypeAttributes, xmlnsAlias,
            identifier, memberClassFqn, unlimitedCount, availableChildren, excludedTags, excludedClasses, members,
        )

        override fun toString(): String = "$kind ${xmlElement ?: type.orEmpty()} -> ${classFqn ?: memberClassFqn}"
    }

    /** The elements, element groups and actions group of a component, element, facet, data component or action. */
    private class Composition(val elements: List<Description>, val groups: List<Description>, val actionsGroup: Description?)

    private val classes = context.classes

    val descriptions: List<Description> by lazy {
        context.scopeClasses(StudioMeta.UI_KIT).flatMap { kit -> kit.info.methods.flatMap(::descriptionsOf) } + PREDEFINED
    }

    private val named: Map<String, List<Description>> by lazy {
        descriptions.filter { it.xmlElement != null && it.kind != Kind.ACTION }.groupBy { it.xmlElement!! }
    }

    /** The names of elements and element groups that components, facets, data components or predefined elements have too. */
    private val elementNames: Set<String> by lazy {
        named.filterValues { namesakes ->
            namesakes.any { it.kind == Kind.ELEMENT || it.kind == Kind.ELEMENTS_GROUP } && namesakes.any { it.kind in COMPONENT_KINDS }
        }.keys
    }

    /**
     * The names of components, facets, data components and predefined elements only, which no element or element group
     * has (Studio's `isAnchorName`): an element of the name is that component wherever it is.
     */
    private val anchorNames: Set<String> by lazy {
        named.filterValues { namesakes ->
            namesakes.any { it.kind in COMPONENT_KINDS } && namesakes.none { it.kind == Kind.ELEMENT || it.kind == Kind.ELEMENTS_GROUP }
        }.keys - SHARED_NAMES
    }

    private val elements: List<Description> by lazy { descriptions.filter { it.kind == Kind.ELEMENT } }
    private val elementsGroups: List<Description> by lazy { descriptions.filter { it.kind == Kind.ELEMENTS_GROUP } }
    private val actionsGroups: List<Description> by lazy { descriptions.filter { it.kind == Kind.ACTIONS_GROUP } }

    private val actions: List<Description> by lazy {
        val application = applicationActions()
        val replaced = application.mapNotNullTo(HashSet()) { it.type }
        descriptions.filter { it.kind == Kind.ACTION && it.type !in replaced } + application
    }

    private val applicationActionSet: Set<Description> by lazy {
        actions.filterTo(HashSet()) { action -> action.classFqn?.startsWith(JMIX_PACKAGE) == false }
    }

    /** Before Jmix 2.7, by the version of `jmix-flowui-kit` on the classpath; the latest Jmix if it isn't known. */
    private val isJmix27Plus: Boolean by lazy {
        context.classpath.firstNotNullOfOrNull { KIT_JAR.matchEntire(it.fileName?.toString().orEmpty()) }
            ?.let { match -> match.groupValues[1].toInt() to match.groupValues[2].toInt() }
            ?.let { (major, minor) -> major > 2 || (major == 2 && minor >= 7) }
            ?: true
    }

    private val resolved = HashMap<String, ClassInfo?>()
    private val groupProperties = HashMap<String, List<AnnotationInfo>>()
    private val compositions = IdentityHashMap<Description, Composition>()
    private val groupMembers = IdentityHashMap<Description, List<Description>>()

    /** The description of the element; null if the kits don't describe it. */
    fun describe(element: XmlElement): Description? {
        if (element.name == ACTION && element.parent?.name == ACTIONS) return describeAction(element)
        return component(element) ?: describeInTree(element)
    }

    /** The class of the element's description; null if it has none or it isn't on the classpath. */
    fun componentClass(element: XmlElement): ClassInfo? = describe(element)?.classFqn?.let(::find)

    /**
     * The class of the object Jmix creates for the element, where the kits describe it with a class Jmix doesn't
     * create; else that of its description ([componentClass]). The `editorActionsColumn` of Jmix's `dataGrid` or
     * `treeDataGrid` is a `DataGridColumn`: the kit describes it with its own `EditorActionsColumn`, a class that only
     * describes the element and isn't public, and Jmix adds the column with `addComponentColumn`
     * (`AbstractGridLoader.createEditColumn`), which returns a `DataGridColumn` as for every other column. Studio's
     * `FlowComponentUtils.findEditorActionsColumnClass` takes the same.
     */
    fun createdClass(element: XmlElement): ClassInfo? {
        if (isJmixEditorActionsColumn(element)) find(FlowUi.DATA_GRID_COLUMN)?.let { return it }
        return componentClass(element)
    }

    /**
     * The class of the object Jmix creates for the element, as Studio's `FlowComponentTypeResolver` takes it: the
     * class an attribute marked `useAsInjectionType` names, as the `class` of a `fragment` or of a generic
     * `component`, else [createdClass]; null if unknown or not on the classpath.
     */
    fun injectionClass(element: XmlElement): ClassInfo? {
        val description = describe(element) ?: return null
        description.injectionTypeAttributes
            .firstNotNullOfOrNull { element.attribute(it)?.trim()?.takeIf(::isQualifiedName) }
            ?.let(::find)
            ?.let { return it }
        return createdClass(element)
    }

    private fun isJmixEditorActionsColumn(element: XmlElement): Boolean {
        if (element.name != EDITOR_ACTIONS_COLUMN || !DescriptorElements.isFlowElement(element)) return false
        val grid = element.parent?.takeIf { it.name == COLUMNS }?.parent ?: return false
        return grid.name in JMIX_GRIDS && DescriptorElements.isFlowElement(grid)
    }

    /** The elements of an element group: in a component as composed for it, else all whose class extends the group's. */
    fun groupMembers(group: Description): List<Description> = if (group.kind == Kind.ELEMENTS_GROUP) members(group) else emptyList()

    /**
     * The elements, element groups and the actions group a component, element, facet or data component has (Studio's
     * `getAllElementsAndGroups`); empty for another description.
     */
    fun elementsAndGroups(description: Description): List<Description> {
        if (!description.isContainer) return emptyList()
        val composition = composition(description)
        return composition.elements + composition.groups + listOfNotNull(composition.actionsGroup)
    }

    /** The class with the name; a canonical name of a nested class, as the kits write them, included. */
    fun find(name: String): ClassInfo? {
        if (resolved.containsKey(name)) return resolved[name]
        var candidate = name
        var found = classes.find(candidate)
        while (found == null && '.' in candidate) {
            val dot = candidate.lastIndexOf('.')
            candidate = candidate.substring(0, dot) + '$' + candidate.substring(dot + 1)
            found = classes.find(candidate)
        }
        resolved[name] = found
        return found
    }

    /**
     * Studio's `getComponent(tag)`: the component of the element's name, as Jmix finds the loader of a component by the
     * local name; the namespace counts for the root of a tabbed-mode main view only. A name that an element or an
     * elements group has too is looked up in the parent first, whose loader reads its elements: the element is the
     * parent's whatever component has its name, and the component if the parent has no such element or isn't known.
     */
    private fun component(element: XmlElement): Description? {
        val namespace = element.namespace.takeIf { element.name == MAIN_VIEW && it == TABBED_MAIN_VIEW_NAMESPACE }
        val shared = (element.name in SHARED_NAMES || element.name in elementNames) &&
            !(element.name == SELECT && element.namespace != CHARTS_NAMESPACE)
        if (!shared) return componentNamed(element, namespace)
        val description = describeInTree(element) ?: return componentNamed(element, namespace)
        return description.takeIf { it.isContainer }
    }

    /**
     * Studio's `getDescriptionInTree`: the description of the element among what the element around it holds, else by
     * its name. The element around is described the same way, up to the nearest one described by its name alone, as
     * the loader of a component reads the elements below it: a component whose name no element has ([anchorNames]),
     * or the root.
     */
    private fun describeInTree(element: XmlElement): Description? {
        val parent = element.parent ?: return describeByName(element)
        return describeInParent(element, parent)
    }

    // Studio's `getAncestorDescription`
    private fun describeAncestor(element: XmlElement): Description? {
        val parent = element.parent ?: return describeByName(element)
        return if (element.name in anchorNames) component(element) else describeInParent(element, parent)
    }

    private fun describeInParent(element: XmlElement, parent: XmlElement): Description? {
        val parentDescription = describeAncestor(parent) ?: return null
        return memberOf(parentDescription, element) ?: describeByName(element)
    }

    private fun memberOf(parent: Description, element: XmlElement): Description? = when {
        parent.isContainer -> elementOrGroup(parent, element) ?: actionOrActionsGroup(parent, element)
        parent.kind == Kind.ACTIONS_GROUP -> actionIn(parent, element)
        parent.kind == Kind.ACTION -> elementOrGroup(parent, element)
        parent.kind == Kind.ELEMENTS_GROUP -> members(parent).firstOrNull { it.hasEquivalentTag(element) }
        else -> null
    }

    private fun elementOrGroup(parent: Description, element: XmlElement): Description? {
        val composition = composition(parent)
        return composition.groups.firstOrNull { it.hasEquivalentTag(element) } ?: composition.elements.firstOrNull { it.hasEquivalentTag(element) }
    }

    private fun actionOrActionsGroup(parent: Description, element: XmlElement): Description? {
        val group = composition(parent).actionsGroup ?: return null
        return if (group.hasEquivalentTag(element)) group else actionIn(group, element)
    }

    /** The action of the group with the element's `type`; null if several classes have the type. */
    private fun actionIn(group: Description, element: XmlElement): Description? {
        if (element.name != ACTION) return null
        val type = element.attribute(TYPE)?.trim().orEmpty()
        val candidates = members(group).filter { it.type.orEmpty() == type }
        return candidates.takeIf { list -> list.isNotEmpty() && list.map { it.classFqn }.distinct().size == 1 }?.first()
    }

    // Studio's `getDescription(tag, module)`: by the name only
    private fun describeByName(element: XmlElement): Description? {
        if (element.name == ACTIONS) viewActionsGroup(element)?.let { return it }
        componentNamed(element, element.namespace)?.let { return it }
        named[element.name].orEmpty().firstOrNull { it.kind == Kind.ELEMENTS_GROUP && it.hasNamespace(element.namespace) }?.let { return it }
        if (element.name == MAIN_TAB_SHEET) {
            return named[element.name].orEmpty().firstOrNull { it.kind == Kind.ELEMENT && it.hasNamespace(element.namespace) }
        }
        return null
    }

    /** The actions group of a view, fragment or main view's `actions`: the one whose target is its controller class. */
    private fun viewActionsGroup(element: XmlElement): Description? {
        val root = element.parent?.takeIf { it.parent == null } ?: return null
        val controllerClass = when (root.name) {
            VIEW -> VIEW_CLASS
            MAIN_VIEW -> if (root.namespace == TABBED_MAIN_VIEW_NAMESPACE) TABBED_MAIN_VIEW_CLASS else MAIN_VIEW_CLASS
            FRAGMENT -> FRAGMENT_CLASS
            else -> return null
        }
        return actionsGroups.firstOrNull { controllerClass in it.target }
    }

    /**
     * Studio's `getComponent(module, xmlLocalName, xmlns)`: the component of the element's name, or with a namespace a
     * component or predefined element of the name in it; else a facet, data component or predefined element of the
     * name, whatever its namespace.
     */
    private fun componentNamed(element: XmlElement, namespace: String?): Description? {
        val namesakes = named[element.name].orEmpty()
        val component = if (namespace.isNullOrBlank()) namesakes.firstOrNull { it.kind == Kind.COMPONENT }
        else namesakes.firstOrNull { it.kind == Kind.COMPONENT && it.hasNamespace(namespace) }
            ?: namesakes.firstOrNull { it.kind == Kind.PREDEFINED && it.hasNamespace(namespace) }
        return component ?: NAMED_KINDS.firstNotNullOfOrNull { kind -> namesakes.firstOrNull { it.kind == kind } }
    }

    /** The action with the element's `type`, the base action without one; null if several classes have the type. */
    private fun describeAction(element: XmlElement): Description? {
        val type = element.attribute(TYPE)?.trim().orEmpty()
        val candidates = actions.filter { it.type.orEmpty() == type }
        return candidates.takeIf { list -> list.isNotEmpty() && list.map { it.classFqn }.distinct().size == 1 }?.first()
    }

    private fun composition(description: Description): Composition = compositions.getOrPut(description) {
        val ownerClass = description.classFqn?.let(::find)
        if (ownerClass == null || description.kind !in COMPOSED_KINDS) return@getOrPut EMPTY_COMPOSITION
        val elements = elements.filter { suits(ownerClass, description, it) }.overridden(description)
        val groups = elementsGroups.filter { suits(ownerClass, description, it) }.overridden(description)
            .map { group -> group.withMembers(members(group).filterNot { matches(ownerClass, description, it.unsupportedTarget) }) }
        val actionsGroup = if (description.kind == Kind.ACTION) null
        else actionsGroups.filter { suits(ownerClass, description, it) }.overridden(description).firstOrNull()
            ?.let { group -> group.withMembers(members(group).filterNot { matches(ownerClass, description, it.unsupportedTarget) }) }
        Composition(elements, groups, actionsGroup)
    }

    /** The elements or actions of a group: in a component as composed for it, else all whose class extends the group's. */
    private fun members(group: Description): List<Description> {
        group.members?.let { return it }
        return groupMembers.getOrPut(group) {
            val baseClass = group.memberClassFqn?.takeIf { it.isNotBlank() }?.let(::find) ?: return@getOrPut emptyList()
            when (group.kind) {
                Kind.ELEMENTS_GROUP -> elements.filter { element ->
                    val elementClass = element.classFqn?.let(::find) ?: return@filter false
                    classes.isSubtype(elementClass, baseClass.name) && !isExcluded(group, element, elementClass)
                }
                Kind.ACTIONS_GROUP -> actions.filter { action ->
                    if (action.type.isNullOrEmpty() || action in applicationActionSet) return@filter true
                    val actionClass = action.classFqn?.let(::find) ?: return@filter false
                    classes.isSubtype(actionClass, baseClass.name) && !isExcluded(group, action, actionClass)
                }
                else -> emptyList()
            }.overridden(group)
        }
    }

    private fun isExcluded(group: Description, member: Description, memberClass: ClassInfo): Boolean =
        member.xmlNameWithAlias in group.excludedTags || group.excludedClasses.any { excluded ->
            member.classFqn == excluded || isA(memberClass, excluded)
        }

    // Studio's `filterByTarget`
    private fun suits(ownerClass: ClassInfo, owner: Description, candidate: Description): Boolean =
        matches(ownerClass, owner, candidate.target) && !matches(ownerClass, owner, candidate.unsupportedTarget)

    // Studio's `checkTarget`: by `tag:`, by `identifier:`, else by class
    private fun matches(ownerClass: ClassInfo, owner: Description, target: List<String>): Boolean {
        val tags = target.filter { it.startsWith(TAG_PREFIX) }.map { it.removePrefix(TAG_PREFIX) }.filter { it.isNotBlank() }
        val identifiers = target.filter { it.startsWith(IDENTIFIER) }
        if (owner.xmlNameWithAlias in tags) return true
        owner.identifierWithPrefix?.let { if (it in identifiers) return true }
        return target.filterNot { it.startsWith(TAG_PREFIX) || it.startsWith(IDENTIFIER) }.any { isA(ownerClass, it) }
    }

    /**
     * Studio's `filterOverriddenDescriptions`: of the descriptions with one name (one type for actions), the one in the
     * owner's namespace, else the one whose target names the owner and whose unsupported target doesn't, else the first.
     */
    private fun List<Description>.overridden(owner: Description): List<Description> {
        val id = owner.identifierWithPrefix
        val tag = owner.xmlNameWithAlias
        val xmlns = owner.xmlns
        val classFqn = if (owner.kind == Kind.ACTIONS_GROUP) owner.memberClassFqn else owner.classFqn
        val ownerTarget = if (owner.kind in TARGETED_KINDS) owner.target else emptyList()
        fun names(target: String): Boolean =
            (target.startsWith(TAG_PREFIX) && target.removePrefix(TAG_PREFIX) == tag) || (target.startsWith(IDENTIFIER) && id != null && id == target)
        return groupBy { if (it.kind == Kind.ACTION) it.type else it.xmlElement }.values.map { candidates ->
            if (candidates.size == 1) return@map candidates.first()
            candidates.firstOrNull { !xmlns.isNullOrBlank() && it.hasNamespace(xmlns) }
                ?: candidates.firstOrNull {
                    val byTarget = it.target.isEmpty() || it.target.any { target -> names(target) || (!classFqn.isNullOrBlank() && target == classFqn) }
                    val byUnsupportedTarget = it.unsupportedTarget.isEmpty() || it.unsupportedTarget.none { target ->
                        names(target) || (!classFqn.isNullOrBlank() && target == classFqn) || ownerTarget.contains(target)
                    }
                    byTarget && byUnsupportedTarget
                }
                ?: candidates.first()
        }
    }

    /** The class is [target] or extends it. */
    private fun isA(classInfo: ClassInfo, target: String): Boolean = classes.isSubtype(classInfo, find(target)?.name ?: target)

    /**
     * The `@ActionType` classes outside `io.jmix` that extend `BaseAction` and aren't abstract: Jmix registers concrete
     * classes only (`ActionsConfiguration.isCandidateViewController`).
     */
    private fun applicationActions(): List<Description> =
        context.scopeClasses(FlowUi.ACTION_TYPE)
            .map { it.info }
            .filter { !it.name.startsWith(JMIX_PACKAGE) && !it.isAbstract }
            .filter { classes.isSubtype(it, StudioMeta.BASE_ACTION) }
            .mapNotNull { action ->
                val type = action.annotation(FlowUi.ACTION_TYPE)?.string(VALUE)?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                Description(Kind.ACTION, ACTION, null, action.name, emptyList(), emptyList(), type, emptyList())
            }

    private fun descriptionsOf(method: MethodInfo): List<Description> = buildList {
        method.annotation(StudioMeta.COMPONENT)?.let { add(of(Kind.COMPONENT, it)) }
        method.annotation(StudioMeta.FACET)?.let { add(of(Kind.FACET, it)) }
        method.annotation(StudioMeta.DATA_COMPONENT)?.let { add(of(Kind.DATA_COMPONENT, it)) }
        method.annotation(StudioMeta.ELEMENT)?.let { add(of(Kind.ELEMENT, it)) }
        method.annotation(StudioMeta.ELEMENTS_GROUP)?.let { add(of(Kind.ELEMENTS_GROUP, it)) }
        method.annotation(StudioMeta.ACTION)?.let { add(of(Kind.ACTION, it)) }
        method.annotation(StudioMeta.ACTIONS_GROUP)?.let { add(of(Kind.ACTIONS_GROUP, it)) }
    }

    private fun of(kind: Kind, declared: AnnotationInfo): Description {
        val annotation = classes.withDefaults(declared)
        val properties = annotation.annotations(PROPERTIES) + annotation.classNames(PROPERTY_GROUPS).flatMap(::groupProperties)
        val xmlElement = if (kind == Kind.ACTION) ACTION else annotation.string(XML_ELEMENT)?.takeIf { it.isNotBlank() }
            ?: ACTIONS.takeIf { kind == Kind.ACTIONS_GROUP }
        val target = annotation.strings(TARGET)
        val excluded = annotation.annotations(EXCLUDED_ELEMENTS_INFO).firstOrNull()
        return Description(
            kind = kind,
            xmlElement = xmlElement,
            xmlns = annotation.string(XMLNS)?.takeIf { it.isNotBlank() },
            classFqn = annotation.string(CLASS_FQN)?.takeIf { it.isNotBlank() },
            target = if (xmlElement == PROPERTIES && !isJmix27Plus) target - COMPONENT_CLASS else target,
            unsupportedTarget = annotation.strings(UNSUPPORTED_TARGET),
            type = annotation.string(TYPE)?.takeIf { it.isNotBlank() },
            injectionTypeAttributes = properties
                .filter { it.boolean(USE_AS_INJECTION_TYPE) == true }
                .mapNotNull { it.string(XML_ATTRIBUTE)?.takeIf { name -> name.isNotBlank() } },
            xmlnsAlias = annotation.string(XMLNS_ALIAS)?.takeIf { it.isNotBlank() },
            identifier = annotation.string(IDENTIFIER)?.takeIf { it.isNotBlank() },
            memberClassFqn = (annotation.string(ELEMENT_CLASS_FQN) ?: annotation.string(ACTION_CLASS_FQN))?.takeIf { it.isNotBlank() },
            // As Studio sets it without a value: elements unlimited, groups once
            unlimitedCount = annotation.boolean(UNLIMITED_COUNT) ?: (kind != Kind.ELEMENTS_GROUP),
            availableChildren = annotation.annotations(AVAILABLE_CHILDREN).firstOrNull()?.let(::availableChildren) ?: AvailableChildren.EMPTY,
            excludedTags = excluded?.strings(EXCLUDED_TAGS).orEmpty(),
            excludedClasses = excluded?.strings(EXCLUDED_CLASSES).orEmpty(),
        )
    }

    /**
     * The children a component allows. In a kit whose annotations have no `enableInspection` (Jmix 2.5's), an
     * `ANY_TAG` entry with `maxCount = 0` isn't checked: such entries are on `h1` to `h6` and the other HTML
     * components, which do take children, and the later kits turn exactly them off. Studio checks them for such a kit.
     */
    private fun availableChildren(annotation: AnnotationInfo): AvailableChildren {
        fun infos(member: String) = annotation.annotations(member).map { info ->
            val qualifiedName = info.string(QUALIFIED_NAME).orEmpty()
            val maxCount = info.long(MAX_COUNT) ?: 0
            val allowsNone = member == AVAILABLE_TAGS && qualifiedName == ANY_TAG && maxCount == 0L
            ChildInfo(qualifiedName, maxCount, info.boolean(ENABLE_INSPECTION) ?: !allowsNone)
        }
        return AvailableChildren(infos(AVAILABLE_TAGS), infos(AVAILABLE_CLASSES), annotation.long(TOTAL_CHILDREN_COUNT) ?: Long.MAX_VALUE)
    }

    /** The properties of a property group (Jmix 3.0 and later) and of the groups it extends. */
    private fun groupProperties(name: String): List<AnnotationInfo> {
        groupProperties[name]?.let { return it }
        groupProperties[name] = emptyList() // a group that extends itself
        val group = classes.find(name)
        val properties = group?.annotation(StudioMeta.PROPERTY_GROUP)?.annotations(PROPERTIES).orEmpty() +
            group?.interfaceNames.orEmpty().flatMap(::groupProperties)
        groupProperties[name] = properties
        return properties
    }

    private fun isQualifiedName(value: String): Boolean =
        value.isNotEmpty() && value.split('.').all { part -> part.isNotEmpty() && Character.isJavaIdentifierStart(part[0]) && part.all(Character::isJavaIdentifierPart) }

    private companion object {
        const val ACTION = "action"
        const val ACTIONS = "actions"
        const val EDITOR_ACTIONS_COLUMN = "editorActionsColumn"
        const val COLUMNS = "columns"
        val JMIX_GRIDS = setOf("dataGrid", "treeDataGrid")
        const val SELECT = "select"
        const val ICON = "icon"
        const val VIEW = "view"
        const val MAIN_VIEW = "mainView"
        const val FRAGMENT = "fragment"
        const val MAIN_TAB_SHEET = "mainTabSheet"
        const val TYPE = "type"
        const val PROPERTIES = "properties"
        const val PROPERTY_GROUPS = "propertyGroups"
        const val XML_ELEMENT = "xmlElement"
        const val XML_ATTRIBUTE = "xmlAttribute"
        const val XMLNS = "xmlns"
        const val XMLNS_ALIAS = "xmlnsAlias"
        const val CLASS_FQN = "classFqn"
        const val ELEMENT_CLASS_FQN = "elementClassFqn"
        const val ACTION_CLASS_FQN = "actionClassFqn"
        const val TARGET = "target"
        const val UNSUPPORTED_TARGET = "unsupportedTarget"
        const val USE_AS_INJECTION_TYPE = "useAsInjectionType"
        const val UNLIMITED_COUNT = "unlimitedCount"
        const val AVAILABLE_CHILDREN = "availableChildren"
        const val AVAILABLE_TAGS = "availableTags"
        const val AVAILABLE_CLASSES = "availableClasses"
        const val TOTAL_CHILDREN_COUNT = "totalChildrenCount"
        const val QUALIFIED_NAME = "qualifiedName"
        const val MAX_COUNT = "maxCount"
        const val ENABLE_INSPECTION = "enableInspection"
        const val ANY_TAG = "\${ANY_TAG}"
        const val EXCLUDED_ELEMENTS_INFO = "excludedElementsInfo"
        const val EXCLUDED_TAGS = "excludedTags"
        const val EXCLUDED_CLASSES = "excludedClasses"
        const val IDENTIFIER = "identifier"
        const val IDENTIFIER_PREFIX = "identifier:"
        const val TAG_PREFIX = "tag:"
        const val VALUE = "value"
        const val JMIX_PACKAGE = "io.jmix."
        const val COMPONENT_CLASS = "com.vaadin.flow.component.Component"
        const val VIEW_CLASS = "io.jmix.flowui.view.View"
        const val MAIN_VIEW_CLASS = "io.jmix.flowui.app.main.StandardMainView"
        const val TABBED_MAIN_VIEW_CLASS = "io.jmix.tabbedmode.app.main.StandardTabbedModeMainView"
        const val FRAGMENT_CLASS = "io.jmix.flowui.fragment.Fragment"
        const val CHARTS_NAMESPACE = "http://jmix.io/schema/charts/ui"
        const val TABBED_MAIN_VIEW_NAMESPACE = "http://jmix.io/schema/tabmod/main-view"

        val KIT_JAR = Regex("""jmix-flowui-kit-(\d+)\.(\d+)[^/]*\.jar""")

        val COMPONENT_KINDS = listOf(Kind.COMPONENT, Kind.FACET, Kind.DATA_COMPONENT, Kind.PREDEFINED)

        /** The kinds Studio finds by the name only, after the components. */
        val NAMED_KINDS = listOf(Kind.FACET, Kind.DATA_COMPONENT, Kind.PREDEFINED)
        val CONTAINER_KINDS = setOf(Kind.COMPONENT, Kind.FACET, Kind.DATA_COMPONENT, Kind.ELEMENT, Kind.PREDEFINED)
        val COMPOSED_KINDS = setOf(Kind.COMPONENT, Kind.FACET, Kind.DATA_COMPONENT, Kind.ELEMENT, Kind.ACTION)
        val IDENTIFIED_KINDS = setOf(Kind.ELEMENT, Kind.ELEMENTS_GROUP, Kind.ACTIONS_GROUP)
        val TARGETED_KINDS = setOf(Kind.ELEMENT, Kind.ELEMENTS_GROUP, Kind.ACTIONS_GROUP, Kind.ACTION)

        val EMPTY_COMPOSITION = Composition(emptyList(), emptyList(), null)

        /** The `data` and `facets` elements, which Studio describes itself (`updatePredefinedDescriptions`). */
        val PREDEFINED = listOf("data", "facets").map { name ->
            Description(Kind.PREDEFINED, name, null, null, emptyList(), emptyList(), null, emptyList())
        }

        /**
         * Names that elements share with components (Studio's `ELEMENT_AS_COMPONENT_NAMES`), which [elementNames] holds
         * as well when their kits are on the classpath.
         */
        val SHARED_NAMES = setOf(
            "collection", "instance", "propertyFilter", "jpqlFilter", "component", "header", SELECT, ICON, "image",
            "svgIcon", "fontIcon",
        )
    }
}
