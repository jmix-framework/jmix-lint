package io.jmix.lint.core.rules.fetchplan

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.CLASS
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.ENTITY

class FetchPlanClassAttributeRule : Rule {

    override val info = RuleInfo(
        id = "JmixFetchPlanClassAttribute",
        name = "Required \"class\" attribute of the fetch plan",
        description = "Reports a fetch plan in a fetch plan configuration file that has neither a class nor an " +
            "entity attribute.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> =
        FetchPlanConfigs.of(context).flatMap { document ->
            FetchPlanConfigs.fetchPlans(document)
                .filter { !it.hasAttribute(CLASS) && !it.hasAttribute(ENTITY) }
                .map {
                    finding(
                        "\"class\" or \"entity\" attribute required",
                        context.locate(document.file, it),
                        "${document.file.resourcePath}#fetchPlan@${it.line}",
                    )
                }
        }
}
