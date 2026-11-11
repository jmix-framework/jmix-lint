package io.jmix.lint.core

data class RuleFailure(
    val ruleId: String,
    val message: String,
)

/**
 * @property module Gradle path of the checked module, e.g. `:core`
 */
data class LintResult(
    val rules: List<RuleInfo>,
    val findings: List<Finding>,
    val ruleFailures: List<RuleFailure>,
    val module: String = ":",
) {
    fun count(severity: Severity): Int = findings.count { it.severity == severity }

    fun findingsAtLeast(severity: Severity): List<Finding> = findings.filter { it.severity >= severity }
}

class LintEngine(private val rules: List<Rule>) {

    fun run(context: LintContext, disabledRules: Set<String> = emptySet()): LintResult {
        val activeRules = rules.filter { it.info.id !in disabledRules }
        val findings = mutableListOf<Finding>()
        val failures = mutableListOf<RuleFailure>()
        for (rule in activeRules) {
            try {
                findings += rule.check(context)
            } catch (e: Exception) {
                failures += RuleFailure(rule.info.id, e.toString())
            }
        }
        return LintResult(activeRules.map { it.info }, findings.sortedWith(FINDING_ORDER), failures, context.module)
    }

    private companion object {
        val FINDING_ORDER: Comparator<Finding> = compareBy(
            { it.location?.file ?: "" },
            { it.location?.line ?: 0 },
            { it.location?.column ?: 0 },
            { it.ruleId },
            { it.message },
        )
    }
}
