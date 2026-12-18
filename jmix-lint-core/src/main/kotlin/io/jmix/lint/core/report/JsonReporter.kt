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
                // Only when a baseline was applied: findings are then the new ones
                "baselined" to result.baseline?.baselined?.size,
                "fixed" to result.baseline?.fixed?.size,
            ),
            "rules" to result.rules.map { it.id },
            "findings" to result.findings.map { finding(it, result.module) },
            "suppressed" to result.suppressed.map { suppressed ->
                finding(suppressed.finding, result.module).apply {
                    put("suppression", linkedMapOf("kind" to suppressed.suppression.kind, "marker" to suppressed.suppression.marker))
                }
            },
            "baselined" to result.baseline?.baselined?.map { finding(it, result.module) },
            "ruleFailures" to result.ruleFailures.map { failure ->
                linkedMapOf("ruleId" to failure.ruleId, "message" to failure.message)
            },
            "warnings" to result.warnings.map { linkedMapOf("message" to it) },
        )
    )

    /**
     * One report of the results of several modules, as `jmixLintAll` writes it at the root of a build or a composite:
     * the keys of [render], each finding with its module, plus `modules` with the counts of each. [module] is the
     * root's path.
     */
    fun renderAll(results: List<LintResult>, module: String): String {
        val withBaseline = results.any { it.baseline != null }
        val all = CombinedResults.merge(results, module)
        return Json.write(
            linkedMapOf<String, Any?>(
                "tool" to linkedMapOf("name" to JmixLint.NAME, "version" to JmixLint.version),
                "module" to module,
                "modules" to results.map { result -> linkedMapOf<String, Any?>("module" to result.module) + counts(result) },
                "summary" to counts(all).apply {
                    if (withBaseline) {
                        put("baselined", results.sumOf { it.baseline?.baselined?.size ?: 0 })
                        put("fixed", results.sumOf { it.baseline?.fixed?.size ?: 0 })
                    }
                },
                "rules" to all.rules.map { it.id },
                "findings" to CombinedResults.byPosition(results.flatMap { result -> result.findings.map { result.module to it } })
                    .map { (module, finding) -> finding(finding, module) },
                "suppressed" to results.flatMap { result ->
                    result.suppressed.map { suppressed ->
                        finding(suppressed.finding, result.module).apply {
                            put("suppression", linkedMapOf("kind" to suppressed.suppression.kind, "marker" to suppressed.suppression.marker))
                        }
                    }
                },
                "baselined" to if (withBaseline) results.flatMap { result -> result.baseline?.baselined.orEmpty().map { finding(it, result.module) } } else null,
                "ruleFailures" to results.flatMap { result ->
                    result.ruleFailures.map { linkedMapOf("module" to result.module, "ruleId" to it.ruleId, "message" to it.message) }
                },
                "warnings" to results.flatMap { result -> result.warnings.map { linkedMapOf("module" to result.module, "message" to it) } },
            )
        )
    }

    private fun counts(result: LintResult): LinkedHashMap<String, Any?> = linkedMapOf(
        "errors" to result.count(Severity.ERROR),
        "warnings" to result.count(Severity.WARNING),
        "infos" to result.count(Severity.INFO),
        "suppressed" to result.suppressed.size,
    )

    private fun finding(finding: Finding, module: String): LinkedHashMap<String, Any?> = linkedMapOf(
        "module" to module,
        "ruleId" to finding.ruleId,
        "severity" to finding.severity.name,
        "message" to finding.message,
        "hint" to finding.hint,
        "file" to finding.location?.file,
        "line" to finding.location?.line,
        "column" to finding.location?.column,
        "target" to finding.target,
    )
}
