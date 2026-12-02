package io.jmix.lint.core.rules.view

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.bytecode.AnnotationInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.StudioMeta
import io.jmix.lint.core.jmix.scopeClasses
import io.jmix.lint.core.resource.XmlElement

/**
 * The part of Studio's `FlowComponentLibrary` that tells which class an element of a Flow UI descriptor stands for,
 * read, as Studio reads it, from the metadata of the UI kits: the methods of interfaces annotated `@StudioUiKit` in
 * `jmix-flowui-kit`, in the add-ons' kits and in the module, each annotated with `@StudioComponent`,
 * `@StudioElement`, `@StudioAction`, `@StudioDataComponent` or `@StudioFacet`. Without the kits on the classpath
 * nothing is known and the checks that need it are skipped.
 *
 * An element is looked up as Studio's `getDescription` does:
 * - an `action` of an `actions` element by its `type`, the base action without one;
 * - a component, facet or data component by its name, in its namespace (Jmix's own view, fragment and main view
 *   namespaces if the kit names none), except for the names that elements share with components (`collection`,
 *   `instance`, `component`, `icon` and others), which are first looked up in the element around them;
 * - an element by its name among those whose `target` the class of the element around it is, or extends, and
 *   isn't in their `unsupportedTarget`, looked up the same way up to three levels; else the one element with the
 *   name, if all with the name have one class.
 *
 * A kit that needs an add-on (`requiredDependencies`) isn't left out: the classes it names are only found if the
 * add-on is on the classpath.
 *
 * The actions of the module and its classpath outside Jmix (`@ActionType` classes that extend `BaseAction`) are added,
 * as Studio's `FlowActionUtils.findCustomActions` adds those whose type the kits don't describe. One with the type of
 * a described action replaces it, as in Jmix, whose `ActionsImpl` lets the application's actions override the
 * standard ones; with two classes of one type the action isn't known.
 */
internal class ComponentLibrary(private val context: LintContext) {

    enum class Kind { COMPONENT, FACET, DATA_COMPONENT, ELEMENT, ACTION }

    /**
     * What a kit's method describes: its XML element (none for an action), namespace, class, the classes of the
     * elements it can be inside, the action type, and the attributes that name the class Jmix creates instead
     * (`useAsInjectionType`, as the `class` of a `fragment`).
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
    ) {
        override fun toString(): String = "$kind ${xmlElement ?: type.orEmpty()} -> $classFqn"
    }

    private val classes = context.classes

    val descriptions: List<Description> by lazy {
        context.scopeClasses(StudioMeta.UI_KIT).flatMap { kit -> kit.info.methods.flatMap(::descriptionsOf) }
    }

    private val named: Map<String, List<Description>> by lazy {
        descriptions.filter { it.xmlElement != null }.groupBy { it.xmlElement!! }
    }

    private val actions: List<Description> by lazy {
        val application = applicationActions()
        val replaced = application.mapNotNullTo(HashSet()) { it.type }
        descriptions.filter { it.kind == Kind.ACTION && it.type !in replaced } + application
    }

    private val resolved = HashMap<String, ClassInfo?>()

    private val groupProperties = HashMap<String, List<AnnotationInfo>>()

    /** The description of the element; null if the kits don't describe it. */
    fun describe(element: XmlElement): Description? = describe(element, 0)

    /** The class of the element's description; null if it has none or it isn't on the classpath. */
    fun componentClass(element: XmlElement): ClassInfo? = describe(element)?.classFqn?.let(::find)

    /**
     * The class of the object Jmix creates for the element, as Studio's `FlowComponentTypeResolver` takes it: the
     * class an attribute marked `useAsInjectionType` names, as the `class` of a `fragment` or of a generic
     * `component`, else the class of its description; null if unknown or not on the classpath.
     */
    fun injectionClass(element: XmlElement): ClassInfo? {
        val description = describe(element) ?: return null
        description.injectionTypeAttributes
            .firstNotNullOfOrNull { element.attribute(it)?.trim()?.takeIf(::isQualifiedName) }
            ?.let(::find)
            ?.let { return it }
        return description.classFqn?.let(::find)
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

    private fun describe(element: XmlElement, depth: Int): Description? {
        val name = element.name
        if (name == ACTION && element.parent?.name == ACTIONS) return describeAction(element)
        val sharedWithElements = name in SHARED_NAMES && !(name == SELECT && element.namespace != CHARTS_NAMESPACE)
        if (!sharedWithElements) componentNamed(element)?.let { return it }
        val parent = element.parent
        if (parent != null && depth < MAX_DEPTH) {
            describe(parent, depth + 1)?.classFqn?.let(::find)?.let { parentClass ->
                elementIn(element, parentClass)?.let { return it }
            }
        }
        return componentNamed(element) ?: elementNamed(element)
    }

    /** A component, facet or data component with the element's name and namespace, in Studio's order. */
    private fun componentNamed(element: XmlElement): Description? {
        val candidates = named[element.name].orEmpty().filter { inNamespace(it, element) }
        return COMPONENT_KINDS.firstNotNullOfOrNull { kind -> candidates.firstOrNull { it.kind == kind } }
    }

    /** The element with the name that can be inside [parentClass]; null if none, or several of different classes. */
    private fun elementIn(element: XmlElement, parentClass: ClassInfo): Description? {
        val candidates = named[element.name].orEmpty().filter { it.kind == Kind.ELEMENT && inNamespace(it, element) }
            .filter { description ->
                description.target.any { isA(parentClass, it) } && description.unsupportedTarget.none { isA(parentClass, it) }
            }
        return candidates.takeIf { list -> list.map { it.classFqn }.distinct().size == 1 }?.first()
    }

    /** The element with the name, if all elements with it have one class. */
    private fun elementNamed(element: XmlElement): Description? {
        val candidates = named[element.name].orEmpty().filter { it.kind == Kind.ELEMENT && inNamespace(it, element) }
        return candidates.takeIf { list -> list.isNotEmpty() && list.map { it.classFqn }.distinct().size == 1 }?.first()
    }

    /** The action with the element's `type`, the base action without one; null if several classes have the type. */
    private fun describeAction(element: XmlElement): Description? {
        val type = element.attribute(TYPE)?.trim().orEmpty()
        val candidates = actions.filter { it.type.orEmpty() == type }
        return candidates.takeIf { list -> list.isNotEmpty() && list.map { it.classFqn }.distinct().size == 1 }?.first()
    }

    private fun inNamespace(description: Description, element: XmlElement): Boolean =
        if (description.xmlns.isNullOrBlank()) element.namespace in ViewDescriptors.NAMESPACES
        else description.xmlns == element.namespace

    /** The class is [target] or extends it; a target that names an element (`identifier:`) isn't a class. */
    private fun isA(classInfo: ClassInfo, target: String): Boolean {
        if (target.startsWith(IDENTIFIER_PREFIX)) return false
        val targetClass = find(target) ?: return false
        return classes.isSubtype(classInfo, targetClass.name)
    }

    /** The `@ActionType` classes outside `io.jmix` that extend `BaseAction`. */
    private fun applicationActions(): List<Description> =
        context.scopeClasses(FlowUi.ACTION_TYPE)
            .map { it.info }
            .filter { !it.name.startsWith(JMIX_PACKAGE) && classes.isSubtype(it, StudioMeta.BASE_ACTION) }
            .mapNotNull { action ->
                val type = action.annotation(FlowUi.ACTION_TYPE)?.string(VALUE)?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                Description(Kind.ACTION, null, null, action.name, emptyList(), emptyList(), type, emptyList())
            }

    private fun descriptionsOf(method: MethodInfo): List<Description> = buildList {
        method.annotation(StudioMeta.COMPONENT)?.let { add(of(Kind.COMPONENT, it)) }
        method.annotation(StudioMeta.FACET)?.let { add(of(Kind.FACET, it)) }
        method.annotation(StudioMeta.DATA_COMPONENT)?.let { add(of(Kind.DATA_COMPONENT, it)) }
        method.annotation(StudioMeta.ELEMENT)?.let { add(of(Kind.ELEMENT, it)) }
        method.annotation(StudioMeta.ACTION)?.let { add(of(Kind.ACTION, it)) }
    }

    private fun of(kind: Kind, annotation: AnnotationInfo): Description {
        val properties = annotation.annotations(PROPERTIES) + annotation.classNames(PROPERTY_GROUPS).flatMap(::groupProperties)
        return Description(
            kind = kind,
            xmlElement = if (kind == Kind.ACTION) null else annotation.string(XML_ELEMENT)?.takeIf { it.isNotBlank() },
            xmlns = annotation.string(XMLNS)?.takeIf { it.isNotBlank() },
            classFqn = annotation.string(CLASS_FQN)?.takeIf { it.isNotBlank() },
            target = annotation.strings(TARGET),
            unsupportedTarget = annotation.strings(UNSUPPORTED_TARGET),
            type = annotation.string(TYPE)?.takeIf { it.isNotBlank() },
            injectionTypeAttributes = properties
                .filter { it.boolean(USE_AS_INJECTION_TYPE) == true }
                .mapNotNull { it.string(XML_ATTRIBUTE)?.takeIf { name -> name.isNotBlank() } },
        )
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
        const val SELECT = "select"
        const val TYPE = "type"
        const val PROPERTIES = "properties"
        const val PROPERTY_GROUPS = "propertyGroups"
        const val XML_ELEMENT = "xmlElement"
        const val XML_ATTRIBUTE = "xmlAttribute"
        const val XMLNS = "xmlns"
        const val CLASS_FQN = "classFqn"
        const val TARGET = "target"
        const val UNSUPPORTED_TARGET = "unsupportedTarget"
        const val USE_AS_INJECTION_TYPE = "useAsInjectionType"
        const val IDENTIFIER_PREFIX = "identifier:"
        const val VALUE = "value"
        const val JMIX_PACKAGE = "io.jmix."
        const val CHARTS_NAMESPACE = "http://jmix.io/schema/charts/ui"

        /** How many elements up the element around one is looked up (Studio: two, three in maps and icons). */
        const val MAX_DEPTH = 3

        val COMPONENT_KINDS = listOf(Kind.COMPONENT, Kind.FACET, Kind.DATA_COMPONENT)

        /** Names that elements share with components (Studio's `ELEMENT_AS_COMPONENT_NAMES`). */
        val SHARED_NAMES = setOf(
            "collection", "instance", "propertyFilter", "jpqlFilter", "component", "header", SELECT, "icon", "image",
            "svgIcon", "fontIcon",
        )
    }
}
