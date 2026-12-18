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
import io.jmix.lint.core.Hints
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Problem
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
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
        defaultSeverity = Severity.ERROR,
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
        val problems = mutableListOf<Problem>()
        if (!context.classes.isHandlerHolder(classInfo)) {
            // Jmix looks for @Subscribe methods in views and fragments only: this one is never called
            problems += Problem("Event Handler must be located only inside UI controller", severity = Severity.WARNING)
        }
        if (method.returnTypeName != "void") {
            // The listener Jmix creates ignores the returned value
            problems += Problem("Event Handler must have void return type", severity = Severity.INFO)
        }
        val parameters = method.parameterTypeNames
        when (if (parameters.size == 1) ComponentHandlers.isEventClass(context.classes, parameters[0]) else false) {
            // Jmix takes only methods with one EventObject parameter for handlers: this one is never called
            false -> problems += Problem(INVALID_PARAMETERS, severity = Severity.WARNING)
            true -> {
                eventTypeProblem(controllers, handlers, classInfo, method, subscription)?.let { problems += it }
                targetProblem(controllers, classInfo, subscription)?.let { problems += it }
            }
            null -> {}
        }
        return problems.map { finding(it.message, location, method.displayName, it.severity ?: info.defaultSeverity, it.hint) }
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
    ): Problem? {
        val id = subscription.id?.takeIf { subscription.isDescriptorBased && ".@" !in it } ?: return null
        val scope = controllers.scope(classInfo) ?: return null
        val found = scope.findTarget(id, subscription.target) ?: return null
        val element = if (subscription.target == Subscription.COMPONENT && '.' in id) {
            DescriptorElements.componentPart(found, id.substringAfter('.')) ?: return null
        } else {
            found
        }
        val parameter = method.genericParameterTypes.single()
        val expected = handlers.expectedEventType(element, subscription.subject, parameter) ?: return null
        // Jmix: "Target ... does not support event type", when the view opens
        val owner = handlers.handlerClass(element)?.displayName
        val hint = Hints.alternatives(parameter.rawText, handlers.eventTypeNames(element, subscription.subject), "events of `$owner`")
        return Problem(INVALID_PARAMETER_TYPE + expected, hint)
    }

    /**
     * Why the target can't be subscribed to; null if it can, or the descriptor, or one it extends, isn't found. The
     * target is looked up in the descriptor and in those it extends; a part a grid doesn't have, as in
     * `dataGrid.missing`, is missing too ([ViewControllers.isMissingGridPart]).
     */
    private fun targetProblem(controllers: ViewControllers, classInfo: ClassInfo, subscription: Subscription): Problem? {
        if (!subscription.required || !subscription.isDescriptorBased) return null
        val scope = controllers.scope(classInfo) ?: return null
        val id = subscription.id?.substringBefore(".@") ?: return null
        val isPath = subscription.target == Subscription.COMPONENT && '.' in id
        val element = scope.findTarget(id, subscription.target)
            ?.takeUnless { isPath && controllers.isMissingGridPart(scope, it, id.substringAfter('.')) }
            ?: return if (scope.complete) {
                Problem("Unable to find specified ui component", TargetHints.missingId(controllers, scope, id, TargetHints.kind(subscription.target)))
            } else {
                null
            }
        if (DescriptorElements.enclosingLazyTab(element) == null) return null
        return controllers.lazyTabProblem("Handlers for component inside lazy tab are not available")
    }

    private companion object {
        const val INVALID_PARAMETERS = "Event Handler must have single argument with type that extends java.util.EventObject"
        const val INVALID_PARAMETER_TYPE = "Event Handler must have single argument with type that extends "
    }
}
