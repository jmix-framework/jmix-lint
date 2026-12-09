package io.jmix.lint.core.rules.fetchplan

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.NAME

class FetchPlanNameAttributeRule : Rule {

    override val info = RuleInfo(
        id = "JmixFetchPlanNameAttribute",
        name = "Required \"name\" attribute of the fetch plan inside fetch plan config",
        description = "Reports a fetch plan, or a property inside one, without a name attribute in a fetch plan " +
            "configuration file.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> =
        FetchPlanConfigs.of(context).flatMap { document ->
            val unnamed = LinkedHashSet<XmlElement>()
            FetchPlanConfigs.fetchPlans(document).forEach { fetchPlan ->
                (sequenceOf(fetchPlan) + fetchPlan.descendants()).filterTo(unnamed) { !it.hasAttribute(NAME) }
            }
            unnamed.map {
                finding(
                    "\"name\" attribute is not specified",
                    context.locate(document.file, it),
                    "${document.file.resourcePath}#${it.name}@${it.line}",
                )
            }
        }
}
