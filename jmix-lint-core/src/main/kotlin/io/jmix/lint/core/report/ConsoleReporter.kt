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
import io.jmix.lint.core.LintResult

/**
 * The findings as `jmixLint` prints them: one line each in the compiler's format, which IDE consoles link and CI
 * problem matchers parse, and its hint on an indented line under it. At most a number of them, so that a project
 * with hundreds of findings doesn't flood the console, and an agent's context, on every run; the reports have all.
 */
object ConsoleReporter {
    /** The findings printed per module unless `maxPrintedFindings` says otherwise. */
    const val DEFAULT_MAX_FINDINGS = 50

    /**
     * The lines of the findings of [result]: errors first, then warnings and infos, each by file and line; at most
     * [maxFindings] of them (0: all), then a line with how many more there are of each rule, most first.
     *
     * @param report where the rest is, as the remainder line names it
     */
    fun findingLines(result: LintResult, maxFindings: Int, report: String): List<String> {
        // Stable: the engine sorts the findings by file, line and column
        val ordered = result.findings.sortedByDescending { it.severity }
        val printed = if (maxFindings > 0) ordered.take(maxFindings) else ordered
        val lines = printed.flatMap { finding -> listOfNotNull(format(finding), finding.hint?.let { "    Hint: $it" }) }
        val rest = ordered.drop(printed.size)
        if (rest.isEmpty()) return lines
        val byRule = rest.groupingBy { it.ruleId }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .joinToString(", ") { "${it.value} ${it.key}" }
        return lines + "Jmix Lint: ${rest.size} more findings not printed (maxPrintedFindings = $maxFindings): $byRule. See $report"
    }

    /** `file:line:column: SEVERITY [RuleId] message`, or the target or `<project>` without a file. */
    fun format(finding: Finding): String {
        val where = finding.location
            ?.let { listOfNotNull(it.file, it.line, it.column).joinToString(":") }
            ?: finding.target
            ?: "<project>"
        return "$where: ${finding.severity} [${finding.ruleId}] ${finding.message}"
    }
}
