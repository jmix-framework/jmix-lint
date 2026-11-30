package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.Spring
import io.jmix.lint.core.jmix.Vaadin
import io.jmix.lint.core.jmix.isViewOrFragmentController
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement

/**
 * Port of Studio's `InvalidEventHandlerInspection` for Flow UI `@Subscribe` methods, without its check of the
 * event type a component expects, which needs Studio's component library: the class, the return type, the
 * parameter, a target id missing from the descriptor, and a target inside a lazy tab. As on Studio's
 * `feature/jmix-lint` branch, a target isn't looked up when the class's descriptor isn't found, and only a tab
 * of a tab sheet other than its first can be lazy.
 */
class InvalidEventHandlerRule : Rule {

    override val info = RuleInfo(
        id = "JmixInvalidEventHandler",
        name = "Invalid event handler",
        description = "Reports @Subscribe methods outside Flow UI views and fragments, with a return value, " +
            "without a single event parameter, or whose target id the view descriptor doesn't have or puts in a " +
            "lazy tab.",
    )

    override fun check(context: LintContext): List<Finding> {
        val controllers = ViewControllers(context)
        return context.classes.projectClasses.flatMap { classInfo ->
            classInfo.methods.flatMap { method ->
                method.annotation(FlowUi.SUBSCRIBE)?.let { check(context, controllers, classInfo, method, Subscription(it)) }.orEmpty()
            }
        }
    }

    private fun check(
        context: LintContext,
        controllers: ViewControllers,
        classInfo: ClassInfo,
        method: MethodInfo,
        subscription: Subscription,
    ): List<Finding> {
        val location by lazy { context.locate(method) }
        val problems = mutableListOf<String>()
        if (!context.classes.isViewOrFragmentController(classInfo) && !classInfo.isAbstract && !classInfo.isInterface) {
            problems += "Event Handler must be located only inside UI controller"
        }
        if (method.returnTypeName != "void") {
            problems += "Event Handler must have void return type"
        }
        val parameters = method.parameterTypeNames
        when (if (parameters.size == 1) isEventClass(context, parameters[0]) else false) {
            false -> problems += INVALID_PARAMETERS
            true -> targetProblem(controllers, classInfo, subscription)?.let { problems += it }
            null -> {}
        }
        return problems.map { finding(it, location, method.displayName) }
    }

    /** Why the target can't be subscribed to; null if it can, or the descriptor isn't found. */
    private fun targetProblem(controllers: ViewControllers, classInfo: ClassInfo, subscription: Subscription): String? {
        if (!subscription.required || !subscription.isDescriptorBased) return null
        val descriptor = controllers.descriptor(classInfo) ?: return null
        val id = subscription.id?.substringBefore(".@") ?: return null
        val element = findTarget(descriptor, id, subscription.target) ?: return "Unable to find specified ui component"
        return "Handlers for component inside lazy tab are not available".takeIf { isInLazyTab(element) }
    }

    /**
     * The element with the id; for a path such as `dataGrid.create`, an action or another part of a component,
     * the component, whose parts aren't looked up.
     */
    private fun findTarget(descriptor: XmlDocument, id: String, target: String): XmlElement? {
        val elementId = if (target == Subscription.COMPONENT) id.substringBefore('.') else id
        return DescriptorElements.byId(descriptor, elementId)
    }

    /** Inside a lazy tab of a tab sheet: Jmix loads the first tab eagerly whatever its `lazy` says (`TabSheetLoader`). */
    private fun isInLazyTab(element: XmlElement): Boolean =
        DescriptorElements.ancestors(element).any { tab ->
            val tabSheet = tab.parent
            tab.name == TAB && tabSheet?.name == TAB_SHEET && tab.attribute(LAZY).toBoolean() &&
                tabSheet.children.firstOrNull { it.name == TAB } !== tab
        }

    /**
     * True if the parameter type is an event class as Studio's `EventsPsiUtils.isEventClass` decides: a
     * concrete class named `*Event` that extends `EventObject` or Spring's `ApplicationEvent`, or a Vaadin
     * `SelectionEvent`. Null if that can't be decided because a class of its hierarchy isn't on the classpath.
     */
    private fun isEventClass(context: LintContext, typeName: String): Boolean? {
        if (typeName in PRIMITIVES || typeName.endsWith("[]")) return false
        val classes = context.classes
        val eventClass = classes.find(typeName) ?: return null
        val superclasses = classes.superclasses(eventClass)
        val named = !eventClass.isAbstract && !eventClass.isInterface && typeName.endsWith("Event")
        if (named && superclasses.any { it.name == EVENT_OBJECT || it.name == Spring.APPLICATION_EVENT }) return true
        if (classes.isSubtype(eventClass, Vaadin.SELECTION_EVENT)) return true
        val top = superclasses.lastOrNull() ?: eventClass
        return if (top.superclassName == null || top.superclassName == OBJECT) false else null
    }

    private companion object {
        const val INVALID_PARAMETERS = "Event Handler must have single argument with type that extends java.util.EventObject"
        const val EVENT_OBJECT = "java.util.EventObject"
        const val OBJECT = "java.lang.Object"
        const val TAB = "tab"
        const val TAB_SHEET = "tabSheet"
        const val LAZY = "lazy"
        val PRIMITIVES = setOf("boolean", "byte", "char", "short", "int", "long", "float", "double")
    }
}
