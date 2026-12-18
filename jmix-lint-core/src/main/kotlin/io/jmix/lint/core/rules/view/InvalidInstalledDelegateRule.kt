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
import io.jmix.lint.core.resource.XmlElement

/**
 * Port of Studio's `InvalidInstalledDelegateInspection` for Flow UI `@Install` methods: a method of a class that isn't
 * a view or fragment controller; an installation point that the target's class doesn't have, or that can't take a
 * delegate; parameters that don't fit those of the delegate; and a required target (`to`) that neither the
 * controller's descriptor nor the descriptors it extends have. The installation points and the parameter types come
 * from the classes of the UI kits ([ComponentHandlers]).
 *
 * As [InvalidEventHandlerRule] does, and Studio's `feature/jmix-lint` branch (2026-12-01): any view or fragment
 * class, such as a base class of views whose subclasses inherit the method, or an interface may have one
 * ([isHandlerHolder]); a target isn't looked up when the class's descriptor isn't found; and a blank `to`
 * targets the controller, as Jmix installs it (`AutowireUtils.getViewTargetInstance`), so the installation point is
 * a method of the controller's class. For a path such as `dataGrid.create` or `dataGrid.name`, the action or the
 * column of the component is the target, and a part a grid doesn't have is missing; another part of a component,
 * such as a tab, isn't checked. An element whose class isn't known, a target of the host controller and a data
 * context without `@InstallSubject` aren't checked for the installation point.
 */
class InvalidInstalledDelegateRule : Rule {

    override val info = RuleInfo(
        id = "JmixInvalidInstalledDelegate",
        name = "Invalid installed delegate",
        description = "Reports @Install methods outside Flow UI views and fragments, those whose installation point " +
            "the target doesn't have or whose parameters don't fit the delegate, and those whose required target " +
            "the view descriptor doesn't have.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val controllers = ViewControllers(context)
        val handlers = ComponentHandlers(context, ComponentLibrary(context))
        return context.classes.projectClasses.flatMap { classInfo ->
            classInfo.methods.flatMap { method ->
                val annotation = method.annotation(FlowUi.INSTALL) ?: return@flatMap emptyList()
                problems(context, controllers, handlers, classInfo, method, Installation(annotation))
                    .map { finding(it.message, context.locate(method), method.displayName, it.severity ?: info.defaultSeverity, it.hint) }
            }
        }
    }

    private fun problems(
        context: LintContext,
        controllers: ViewControllers,
        handlers: ComponentHandlers,
        classInfo: ClassInfo,
        method: MethodInfo,
        installation: Installation,
    ): List<Problem> {
        val problems = mutableListOf<Problem>()
        if (!context.classes.isHandlerHolder(classInfo)) {
            // Jmix looks for @Install methods in views and fragments only: this one is never installed
            problems += Problem("Delegate can be installed only inside UI controller", severity = Severity.WARNING)
        }
        val scope = if (installation.isDescriptorBased) controllers.scope(classInfo) else null
        // Studio doesn't report what it can't look up: a target of a descriptor that isn't found, or extends one that isn't
        val targetUnknown = installation.isDescriptorBased && scope?.complete != true
        val target = scope?.let { target(controllers, it, installation) }
        // A part of a component other than an action or a column isn't checked
        val element = target?.takeIf { it.isChecked }?.element
        when (val point = installationPoint(context, handlers, classInfo, installation, target, targetUnknown)) {
            is Point.Found -> if (installation.pathPart == null && handlers.isInvalidInstallationPoint(point.method)) {
                problems += Problem("Installation point must be a method with void return type and single, FunctionalInterface type parameter")
            }
            is Point.Missing -> if (installation.required && !targetUnknown) {
                problems += Problem(
                    "Unable to find installation point for delegate",
                    point.targetClass?.let { subjectHint(handlers, it, installation.subject) },
                )
            }
            Point.Unknown -> {}
        }
        if (element != null) {
            handlers.expectedParameterTypes(element, installation.subject, method.genericParameterTypes)
                ?.let { problems += Problem("Install handler must accept parameters: $it") }
        }
        if (installation.required && installation.isDescriptorBased && scope != null && scope.complete && target == null) {
            problems += Problem(
                "Unable to find specified ui component",
                installation.id?.let { TargetHints.missingId(controllers, scope, it, TargetHints.kind(installation.target)) },
            )
        }
        return problems
    }

    /** The element a delegate is installed to; [isChecked] unless it is a part of the element that isn't looked up. */
    private class Target(val element: XmlElement, val isChecked: Boolean)

    /**
     * The element the delegate is installed to: for a path such as `dataGrid.create` or `dataGrid.name`, the action or
     * the column of the component ([DescriptorElements.componentPart]); none for a part a grid doesn't have
     * ([ViewControllers.isMissingGridPart]); for another part, the component, unchecked.
     */
    private fun target(controllers: ViewControllers, scope: DescriptorScope, installation: Installation): Target? {
        val id = installation.id ?: return null
        val found = scope.findTarget(id, installation.target) ?: return null
        if (installation.target != Subscription.COMPONENT || '.' !in id) return Target(found, isChecked = true)
        val part = id.substringAfter('.')
        DescriptorElements.componentPart(found, part)?.let { return Target(it, isChecked = true) }
        if (controllers.isMissingGridPart(scope, found, part)) return null
        return Target(found, isChecked = false)
    }

    /**
     * The subjects the delegates of the target's class have; for a missing `subject`, that one must be given. A class
     * without delegates may have events, which `@Subscribe` handles.
     */
    private fun subjectHint(handlers: ComponentHandlers, targetClass: ClassInfo, subject: String?): String {
        val subjects = handlers.installPoints(targetClass).map { it.subject }
        val className = Hints.className(targetClass.name)
        val alternatives = Hints.alternatives(subject.orEmpty(), subjects, "subjects of `$className`")
            ?: return "`$className` has no delegates to install; handle its events with `@Subscribe`."
        return if (subject == null) "Set `subject`. $alternatives" else alternatives
    }

    private sealed interface Point {
        class Found(val method: MethodInfo) : Point

        /** [targetClass] has no such installation point; null if the target itself isn't found. */
        class Missing(val targetClass: ClassInfo?) : Point
        /** The class the delegate is installed to isn't known. */
        object Unknown : Point
    }

    /**
     * The method the delegate is installed with, as Studio's `FlowHandlerUtils.findInstalledMethodInstallationPoint`
     * finds it: on the class of the target element, the data context or, for a blank `to`, the controller. The class
     * of an element is the one a `fragment` or a generic `component` names, as Jmix installs to the instance
     * (`AbstractInstallDependencyInjector`), else its class in the UI kits ([ComponentHandlers.handlerClass]).
     */
    private fun installationPoint(
        context: LintContext,
        handlers: ComponentHandlers,
        classInfo: ClassInfo,
        installation: Installation,
        target: Target?,
        targetUnknown: Boolean,
    ): Point {
        val targetClass = when {
            installation.target == DATA_CONTEXT -> context.classes.find(FlowUi.DATA_CONTEXT) ?: return Point.Unknown
            installation.isDescriptorBased -> {
                if (targetUnknown) return Point.Unknown
                target ?: return Point.Missing(null)
                if (!target.isChecked) return Point.Unknown
                handlers.handlerClass(target.element) ?: return Point.Unknown
            }
            installation.id == null && installation.target in CONTROLLER_TARGETS -> classInfo
            installation.id == null && installation.target in Subscription.DESCRIPTOR_TARGETS -> return Point.Missing(null)
            else -> return Point.Unknown
        }
        installation.pathPart?.let { part ->
            return handlers.pathInstallationPoint(targetClass, part)?.let(Point::Found) ?: Point.Missing(null)
        }
        handlers.installationPoint(targetClass, installation.subject)?.let { return Point.Found(it) }
        // Without a subject or @InstallSubject the data context's delegate isn't known
        if (installation.target == DATA_CONTEXT && installation.subject == null) return Point.Unknown
        return Point.Missing(targetClass)
    }

    private companion object {
        const val DATA_CONTEXT = "DATA_CONTEXT"
        /** A blank `to` of the default target, and the controller target, install to the controller. */
        val CONTROLLER_TARGETS = setOf(Subscription.COMPONENT, "CONTROLLER")
    }
}
