package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.isHandlerHolder

/**
 * Port of Studio's `InvalidEventHandlerInspection` for Flow UI `@Subscribe` methods: the class, the return type, the
 * parameter, the event type the target publishes ([ComponentHandlers]), a target id missing from the descriptor, and
 * a target inside a lazy tab. As on Studio's
 * `feature/jmix-lint` branch, a target isn't looked up when the class's descriptor isn't found, only a tab
 * of a tab sheet other than its first can be lazy, and the class may be any view or fragment class or an
 * interface ([isHandlerHolder]).
 */
class InvalidEventHandlerRule : Rule {

    override val info = RuleInfo(
        id = "JmixInvalidEventHandler",
        name = "Invalid event handler",
        description = "Reports @Subscribe methods outside Flow UI views and fragments, with a return value, " +
            "without a single event parameter or with one of a type the target doesn't publish, or whose target id " +
            "the view descriptor doesn't have or puts in a lazy tab.",
    )

    override fun check(context: LintContext): List<Finding> {
        val controllers = ViewControllers(context)
        val handlers = ComponentHandlers(context, ComponentLibrary(context))
        return context.classes.projectClasses.flatMap { classInfo ->
            classInfo.methods.flatMap { method ->
                method.annotation(FlowUi.SUBSCRIBE)?.let { check(context, controllers, handlers, classInfo, method, Subscription(it)) }.orEmpty()
            }
        }
    }

    private fun check(
        context: LintContext,
        controllers: ViewControllers,
        handlers: ComponentHandlers,
        classInfo: ClassInfo,
        method: MethodInfo,
        subscription: Subscription,
    ): List<Finding> {
        val location by lazy { context.locate(method) }
        val problems = mutableListOf<String>()
        if (!context.classes.isHandlerHolder(classInfo)) {
            problems += "Event Handler must be located only inside UI controller"
        }
        if (method.returnTypeName != "void") {
            problems += "Event Handler must have void return type"
        }
        val parameters = method.parameterTypeNames
        when (if (parameters.size == 1) ComponentHandlers.isEventClass(context.classes, parameters[0]) else false) {
            false -> problems += INVALID_PARAMETERS
            true -> {
                eventTypeProblem(controllers, handlers, classInfo, method, subscription)?.let { problems += it }
                targetProblem(controllers, classInfo, subscription)?.let { problems += it }
            }
            null -> {}
        }
        return problems.map { finding(it, location, method.displayName) }
    }

    /**
     * The event type the target expects, if the parameter's type doesn't fit it ([ComponentHandlers.expectedEventType]).
     * For an id such as `dataGrid.create` or `dataGrid.name` the target is the action or the column of the component;
     * another part of a component, or an id with `.@`, isn't checked.
     */
    private fun eventTypeProblem(
        controllers: ViewControllers,
        handlers: ComponentHandlers,
        classInfo: ClassInfo,
        method: MethodInfo,
        subscription: Subscription,
    ): String? {
        val id = subscription.id?.takeIf { subscription.isDescriptorBased && ".@" !in it } ?: return null
        val scope = controllers.scope(classInfo) ?: return null
        val found = scope.findTarget(id, subscription.target) ?: return null
        val element = if (subscription.target == Subscription.COMPONENT && '.' in id) {
            DescriptorElements.componentPart(found, id.substringAfter('.')) ?: return null
        } else {
            found
        }
        return handlers.expectedEventType(element, subscription.subject, method.genericParameterTypes.single())
            ?.let { INVALID_PARAMETER_TYPE + it }
    }

    /**
     * Why the target can't be subscribed to; null if it can, or the descriptor, or one it extends, isn't found. The
     * target is looked up in the descriptor and in those it extends; a part a grid doesn't have, as in
     * `dataGrid.missing`, is missing too ([DescriptorElements.isMissingGridPart]).
     */
    private fun targetProblem(controllers: ViewControllers, classInfo: ClassInfo, subscription: Subscription): String? {
        if (!subscription.required || !subscription.isDescriptorBased) return null
        val scope = controllers.scope(classInfo) ?: return null
        val id = subscription.id?.substringBefore(".@") ?: return null
        val isPath = subscription.target == Subscription.COMPONENT && '.' in id
        val element = scope.findTarget(id, subscription.target)
            ?.takeUnless { isPath && DescriptorElements.isMissingGridPart(it, id.substringAfter('.')) }
            ?: return "Unable to find specified ui component".takeIf { scope.complete }
        return "Handlers for component inside lazy tab are not available".takeIf { DescriptorElements.enclosingLazyTab(element) != null }
    }

    private companion object {
        const val INVALID_PARAMETERS = "Event Handler must have single argument with type that extends java.util.EventObject"
        const val INVALID_PARAMETER_TYPE = "Event Handler must have single argument with type that extends "
    }
}
