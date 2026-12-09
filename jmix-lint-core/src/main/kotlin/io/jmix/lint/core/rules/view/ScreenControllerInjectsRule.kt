package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.Hints
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Problem
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.Spring
import io.jmix.lint.core.jmix.StudioMeta
import io.jmix.lint.core.jmix.Vaadin
import io.jmix.lint.core.jmix.isViewOrFragmentController
import io.jmix.lint.core.resource.XmlElement

/**
 * Port of Studio's `ScreenControllerInjectsInspection` for the fields of Flow UI view and fragment controllers. A
 * field annotated with `@ViewComponent` (its `value`, else the field name, is the id) or `@Autowired` (the field
 * name) of a component, action, data container or data loader type is reported:
 *
 * - if no element of the controller's descriptor, or of the descriptors it extends, has the id, unless it is
 *   `@Autowired(required = false)` or a descriptor it extends isn't found. For an id such as `dataGrid.create`, an
 *   action or another part of a component, the component is looked up, as [InvalidEventHandlerRule] does, and a
 *   part a grid doesn't have is missing ([ViewControllers.isMissingGridPart]): Jmix leaves the field null
 *   (`AbstractElementsDependencyInjector.doAutowiring`). Studio looks the whole id up in its component library;
 * - if its element is inside a lazy tab of a tab sheet other than its first, which Jmix loads only when it is
 *   opened (`TabSheetLoader`). The tab is named `tabSheet.tab`, as Studio names it.
 *
 * A field whose element is found is reported if its class isn't the class of the object Jmix creates for the
 * element, or a superclass or interface of it ([ComponentLibrary.injectionClass]); the field's type arguments
 * aren't compared, as Studio compares raw types. For an id such as `dataGrid.create` or `dataGrid.name` the action
 * or the column of the component is compared ([DescriptorElements.componentPart]); another part of a component
 * isn't. An action without a
 * `type` is a custom one, which any subclass of `BaseAction` can hold. A field of the wrong type isn't also
 * reported for a lazy tab. A class that isn't on the classpath, of the field or of the element, isn't compared.
 * Jmix puts elements into `@ViewComponent` fields only, so an `@Autowired` field is compared, and checked for a
 * lazy tab, only if its class is one the missing element is reported for: a Spring bean such as `Notifications`
 * in a field named like an element isn't.
 *
 * A `MessageBundle`, which no element has, is reported if it is injected with `@Autowired` and not
 * `@ViewComponent` in Jmix 2.3 and later, or with `@ViewComponent` and not `@Autowired` before. The version is
 * told by the bytecode of the project's `jmix-flowui`: since 2.3 its `ViewElementsDependencyInjector` creates
 * the message bundle of a view.
 *
 * As in Studio, a class whose descriptor isn't found, such as a base class of views, isn't checked.
 */
class ScreenControllerInjectsRule : Rule {

    override val info = RuleInfo(
        id = "JmixScreenControllerInjects",
        name = "Screen controller injects",
        description = "Reports a component, action, data container or data loader injected into a Flow UI view or " +
            "fragment that its descriptor doesn't have or puts in a lazy tab, or into a field of a type that can't " +
            "hold it, and a MessageBundle injected with an annotation the Jmix version doesn't use for it.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val controllers = ViewControllers(context)
        val library = ComponentLibrary(context)
        val messageBundleByViewComponent by lazy { injectsMessageBundleByViewComponent(context) }
        return context.classes.projectClasses
            .filter { context.classes.isViewOrFragmentController(it) }
            .flatMap { controller ->
                val scope = controllers.scope(controller) ?: return@flatMap emptyList()
                controller.fields.mapNotNull { field ->
                    problem(context, controllers, library, scope, field) { messageBundleByViewComponent }?.let { problem ->
                        finding(problem.message, context.locate(field), field.displayName, problem.severity ?: info.defaultSeverity, problem.hint)
                    }
                }
            }
    }

    private fun problem(
        context: LintContext,
        controllers: ViewControllers,
        library: ComponentLibrary,
        scope: DescriptorScope,
        field: FieldInfo,
        messageBundleByViewComponent: () -> Boolean,
    ): Problem? {
        val viewComponent = field.annotation(FlowUi.VIEW_COMPONENT)
        val autowired = field.annotation(Spring.AUTOWIRED)
        val id = when {
            viewComponent != null -> viewComponent.string(VALUE)?.takeIf { it.isNotBlank() } ?: field.name
            autowired != null -> field.name
            else -> return null
        }
        // A part a grid doesn't have, as in `dataGrid.missing`, is missing too: Jmix leaves the field null
        val element = scope.byId(id.substringBefore('.'))
            ?.takeUnless { '.' in id && controllers.isMissingGridPart(scope, it, id.substringAfter('.')) }
        if (element == null) {
            val required = autowired?.boolean(REQUIRED) ?: true
            if (required && scope.complete && isCheckedType(context, field.typeName)) {
                return Problem("Component cannot be found in view descriptor", TargetHints.missingId(controllers, scope, id, kind(context, field.typeName)))
            }
            if (field.typeName != MESSAGE_BUNDLE) return null
            return when {
                messageBundleByViewComponent() && autowired != null && viewComponent == null -> "$MESSAGE_BUNDLE_ANNOTATION@${FlowUi.VIEW_COMPONENT}"
                !messageBundleByViewComponent() && autowired == null && viewComponent != null -> "$MESSAGE_BUNDLE_ANNOTATION@${Spring.AUTOWIRED}"
                else -> null
            }?.let { Problem(it, severity = Severity.WARNING) }
        }
        // Jmix puts elements into @ViewComponent fields only: an @Autowired field of another class, such as
        // Notifications, is a Spring bean whatever its name
        if (viewComponent == null && !isCheckedType(context, field.typeName)) return null
        val injected = if ('.' in id) DescriptorElements.componentPart(element, id.substringAfter('.')) else element
        injected?.let { wrongType(context, library, field, it) }?.let { return it }
        val lazyTab = DescriptorElements.enclosingLazyTab(element) ?: return null
        return Problem("Component cannot be injected because it is located inside of lazy tab \"${tabName(lazyTab)}\"")
    }

    /** What the id of a field of the class names: a data container, a data loader, else a component or an action. */
    private fun kind(context: LintContext, typeName: String): TargetHints.Kind {
        val type = context.classes.find(typeName) ?: return TargetHints.Kind.COMPONENT
        return when {
            context.classes.isSubtype(type, INSTANCE_CONTAINER) -> TargetHints.Kind.DATA_CONTAINER
            context.classes.isSubtype(type, DATA_LOADER) -> TargetHints.Kind.DATA_LOADER
            else -> TargetHints.Kind.COMPONENT
        }
    }

    /**
     * The tab as it is injected, `tabSheet.tab` as Studio names it in this message (`FlowInjectHelper.getInjectId`).
     * Without an id of the tab sheet it is the tab's id; Studio leaves the name empty then.
     */
    private fun tabName(tab: XmlElement): String {
        val id = tab.attribute(DescriptorElements.ID).orEmpty()
        val tabSheetId = tab.parent?.attribute(DescriptorElements.ID)
        return if (tabSheetId.isNullOrBlank() || id.isBlank()) id else "$tabSheetId.$id"
    }

    /**
     * A component, action, data container or data loader type, as Studio's `FlowInjectionService.getInjectableType`
     * classifies the field's class (a facet, a data context or a bean isn't one); a class of the maps add-on counts as
     * a component. False if the class isn't on the classpath.
     */
    private fun isCheckedType(context: LintContext, typeName: String): Boolean {
        val classes = context.classes
        val type = classes.find(typeName) ?: return false
        if (typeName.startsWith(MAPS_COMPONENTS)) return true
        return when {
            classes.isSubtype(type, FACET) -> false
            classes.isSubtype(type, INSTANCE_CONTAINER) || classes.isSubtype(type, DATA_LOADER) -> true
            classes.isSubtype(type, DATA_CONTEXT) -> false
            else -> classes.isSubtype(type, ACTION) || classes.isSubtype(type, Vaadin.COMPONENT)
        }
    }

    /** Why the field can't hold the object Jmix creates for the element; null if it can, or that isn't known. */
    private fun wrongType(context: LintContext, library: ComponentLibrary, field: FieldInfo, element: XmlElement): Problem? {
        val classes = context.classes
        val injected = library.injectionClass(element) ?: return null
        val fieldClass = classes.find(field.typeName) ?: return null
        if (classes.isSubtype(injected, fieldClass.name)) return null
        // A custom action, which can be of any subclass of BaseAction
        if (injected.name == StudioMeta.BASE_ACTION && classes.isSubtype(fieldClass, StudioMeta.BASE_ACTION)) return null
        val name = Hints.className(injected.name)
        return Problem(
            "Injected type is incorrect (should be ${injected.simpleName})",
            "Jmix creates a `$name` for the element: declare the field as `$name` or one of its supertypes.",
        )
    }

    /**
     * True if the project's Jmix injects a `MessageBundle` into a field annotated with `@ViewComponent` (2.3 and
     * later); also without `jmix-flowui` on the classpath, as the latest version does.
     */
    private fun injectsMessageBundleByViewComponent(context: LintContext): Boolean {
        val classes = context.classes
        if (classes.find(FlowUi.VIEW) == null) return true
        return classes.find(VIEW_ELEMENTS_INJECTOR)?.let { MESSAGE_BUNDLE in it.referencedClassNames } ?: false
    }

    private companion object {
        const val VALUE = "value"
        const val REQUIRED = "required"
        const val MESSAGE_BUNDLE = "io.jmix.flowui.view.MessageBundle"
        const val MESSAGE_BUNDLE_ANNOTATION = "MessageBundle should be injected with "
        const val VIEW_ELEMENTS_INJECTOR = "io.jmix.flowui.sys.autowire.ViewElementsDependencyInjector"
        const val FACET = "io.jmix.flowui.facet.Facet"
        const val INSTANCE_CONTAINER = "io.jmix.flowui.model.InstanceContainer"
        const val DATA_LOADER = "io.jmix.flowui.model.DataLoader"
        const val DATA_CONTEXT = "io.jmix.flowui.model.DataContext"
        const val ACTION = "io.jmix.flowui.kit.action.Action"
        const val MAPS_COMPONENTS = "io.jmix.mapsflowui.component"
    }
}
