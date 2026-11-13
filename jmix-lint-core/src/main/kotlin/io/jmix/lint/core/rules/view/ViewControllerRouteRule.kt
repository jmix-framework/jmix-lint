package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Vaadin
import io.jmix.lint.core.jmix.isViewOrFragmentController

/**
 * The duplicated `@Route` part of Studio's `JmixFlowViewController` inspection. Its other part, the
 * fragment type against the descriptor, needs Studio's component library.
 */
class ViewControllerRouteRule : Rule {

    override val info = RuleInfo(
        id = "JmixFlowViewController",
        name = "View controller semantics",
        description = "Reports view controllers whose @Route value is already used by another view of the " +
            "module. Only the duplicated route check of the Studio inspection is implemented.",
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        val routes = classes.projectClasses
            .filter { classes.isViewOrFragmentController(it) }
            .mapNotNull { controller ->
                val route = controller.annotation(Vaadin.ROUTE)?.string("value")?.takeIf { it.isNotBlank() }
                route?.let { it to controller }
            }
        return routes.groupBy({ it.first }, { it.second })
            .filterValues { it.size > 1 }
            .flatMap { (route, controllers) ->
                controllers.map { controller ->
                    val other = controllers.first { it !== controller }
                    finding(
                        "Duplicated @Route value \"$route\". See ${other.displayName}",
                        context.locate(controller),
                        controller.displayName,
                    )
                }
            }
    }
}
