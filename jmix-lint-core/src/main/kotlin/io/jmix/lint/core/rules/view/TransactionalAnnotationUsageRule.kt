package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Spring
import io.jmix.lint.core.jmix.isViewOrFragmentController

class TransactionalAnnotationUsageRule : Rule {

    override val info = RuleInfo(
        id = "TransactionalAnnotationUsageInspection",
        name = "@Transactional in a view or fragment",
        description = "Reports @Transactional on a view or fragment controller or its methods. Controllers aren't " +
            "Spring beans proxied for transactions, so the annotation has no effect.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            .filter { classes.isViewOrFragmentController(it) }
            .flatMap { controller ->
                val onClass = if (controller.hasAnnotation(Spring.TRANSACTIONAL)) {
                    listOf(finding(MESSAGE, context.locate(controller), controller.displayName))
                } else {
                    emptyList()
                }
                onClass + controller.methods
                    .filter { it.hasAnnotation(Spring.TRANSACTIONAL) }
                    .map { finding(MESSAGE, context.locate(it), it.displayName) }
            }
    }

    private companion object {
        const val MESSAGE = "Don't use @Transactional in views and fragments. Move your transactional code to a Spring Bean."
    }
}
