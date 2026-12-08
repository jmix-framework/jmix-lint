package io.jmix.lint.core

/**
 * @property id the Jmix Studio inspection short name, e.g. `JmixEntityIdMissing`
 * @property name the Jmix Studio inspection display name
 */
data class RuleInfo(
    val id: String,
    val name: String,
    val description: String,
    val defaultSeverity: Severity = Severity.WARNING,
)

interface Rule {
    val info: RuleInfo

    fun check(context: LintContext): List<Finding>
}

fun Rule.finding(
    message: String,
    location: Location? = null,
    target: String? = null,
    severity: Severity = info.defaultSeverity,
    hint: String? = null,
): Finding = Finding(info.id, severity, message, location, target, hint)
