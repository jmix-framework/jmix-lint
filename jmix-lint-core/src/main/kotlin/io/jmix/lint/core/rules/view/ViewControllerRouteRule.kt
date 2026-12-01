package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Vaadin
import io.jmix.lint.core.jmix.isViewOrFragmentController
import io.jmix.lint.core.jmix.scopeClasses

/**
 * The duplicated `@Route` part of Studio's `JmixFlowViewController` inspection: a view or fragment controller of
 * the module whose `@Route` value another controller of the module or of its compile classpath (the modules it
 * depends on, add-ons) also has, as Studio searches the module with its dependencies and libraries. The finding
 * names the first such controller, the module's own first. Its other part, the fragment type against the
 * descriptor, needs Studio's component library.
 */
class ViewControllerRouteRule : Rule {

    override val info = RuleInfo(
        id = "JmixFlowViewController",
        name = "View controller semantics",
        description = "Reports view controllers whose @Route value is already used by another view of the " +
            "module, the modules it depends on or its add-ons. Only the duplicated route check of the Studio " +
            "inspection is implemented.",
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        val routes = context.scopeClasses(Vaadin.ROUTE)
            .filter { classes.isViewOrFragmentController(it.info) }
            .mapNotNull { controller ->
                val route = controller.info.annotation(Vaadin.ROUTE)?.string("value")?.takeIf { it.isNotBlank() }
                route?.let { it to controller }
            }
        return routes.groupBy({ it.first }, { it.second })
            .filterValues { it.size > 1 }
            .flatMap { (route, controllers) ->
                controllers.filter { it.isOwn }.map { controller ->
                    val other = controllers.first { it.info.name != controller.info.name }
                    finding(
                        "Duplicated @Route value \"$route\". See ${other.info.displayName}",
                        context.locate(controller.info),
                        controller.info.displayName,
                    )
                }
            }
    }
}
