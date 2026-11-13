package io.jmix.lint.core.report

import io.jmix.lint.core.Finding
import io.jmix.lint.core.JmixLint
import io.jmix.lint.core.LintResult
import io.jmix.lint.core.Severity

/**
 * Small, stable report format for agents and scripts.
 */
object JsonReporter {
    const val FILE_NAME = "jmix-lint.json"

    fun render(result: LintResult): String = Json.write(
        linkedMapOf<String, Any?>(
            "tool" to linkedMapOf("name" to JmixLint.NAME, "version" to JmixLint.version),
            "module" to result.module,
            "summary" to linkedMapOf(
                "errors" to result.count(Severity.ERROR),
                "warnings" to result.count(Severity.WARNING),
                "infos" to result.count(Severity.INFO),
                "suppressed" to result.suppressed.size,
            ),
            "rules" to result.rules.map { it.id },
            "findings" to result.findings.map { finding(it, result.module) },
            "suppressed" to result.suppressed.map { suppressed ->
                finding(suppressed.finding, result.module).apply {
                    put("suppression", linkedMapOf("kind" to suppressed.suppression.kind, "marker" to suppressed.suppression.marker))
                }
            },
            "ruleFailures" to result.ruleFailures.map { failure ->
                linkedMapOf("ruleId" to failure.ruleId, "message" to failure.message)
            },
            "warnings" to result.warnings.map { linkedMapOf("message" to it) },
        )
    )

    private fun finding(finding: Finding, module: String): LinkedHashMap<String, Any?> = linkedMapOf(
        "module" to module,
        "ruleId" to finding.ruleId,
        "severity" to finding.severity.name,
        "message" to finding.message,
        "file" to finding.location?.file,
        "line" to finding.location?.line,
        "column" to finding.location?.column,
        "target" to finding.target,
    )
}
