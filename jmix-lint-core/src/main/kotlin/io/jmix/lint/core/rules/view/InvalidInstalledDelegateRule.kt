package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.isHandlerHolder

/**
 * Port of Studio's `InvalidInstalledDelegateInspection` for Flow UI `@Install` methods, without its checks of the
 * installation point and of the parameter types, which need Studio's component library: a method of a class that
 * isn't a view or fragment controller, and a required target (`to`) that neither the controller's descriptor nor
 * the descriptors it extends have.
 *
 * As [InvalidEventHandlerRule] does, and Studio's `feature/jmix-lint` branch (2026-12-01): any view or fragment
 * class, such as a base class of views whose subclasses inherit the method, or an interface may have one
 * ([isHandlerHolder]); a target isn't looked up when the class's descriptor isn't found; and a blank `to`
 * targets the controller, as Jmix installs it (`AutowireUtils.getViewTargetInstance`). For a path such as
 * `dataGrid.create`, the component is looked up.
 */
class InvalidInstalledDelegateRule : Rule {

    override val info = RuleInfo(
        id = "JmixInvalidInstalledDelegate",
        name = "Invalid installed delegate",
        description = "Reports @Install methods outside Flow UI views and fragments, and those whose required " +
            "target the view descriptor doesn't have.",
    )

    override fun check(context: LintContext): List<Finding> {
        val controllers = ViewControllers(context)
        return context.classes.projectClasses.flatMap { classInfo ->
            classInfo.methods.flatMap { method ->
                val annotation = method.annotation(FlowUi.INSTALL) ?: return@flatMap emptyList()
                problems(context, controllers, classInfo, Installation(annotation))
                    .map { finding(it, context.locate(method), method.displayName) }
            }
        }
    }

    private fun problems(context: LintContext, controllers: ViewControllers, classInfo: ClassInfo, installation: Installation): List<String> {
        val problems = mutableListOf<String>()
        if (!context.classes.isHandlerHolder(classInfo)) {
            problems += "Delegate can be installed only inside UI controller"
        }
        if (installation.required && installation.isDescriptorBased) {
            val scope = controllers.scope(classInfo)
            if (scope != null && scope.complete && scope.findTarget(installation.id!!, installation.target) == null) {
                problems += "Unable to find specified ui component"
            }
        }
        return problems
    }
}
