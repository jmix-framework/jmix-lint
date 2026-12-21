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
import io.jmix.lint.core.Severity
import java.nio.file.Path

/**
 * The findings as `jmixLint` prints them: one line each in the compiler's format, which IDE consoles link and CI
 * problem matchers parse, and its hint on an indented line under it, with an empty line before each finding and
 * after the last. The file is an absolute path: IntelliJ's Run window and terminal link an absolute path with a line
 * number, not a path relative to the project. At most a number of them, so that a project with hundreds of
 * findings doesn't flood the console, and an agent's context, on every run; the reports have all. The backticks
 * that mark code in hints are left out: they help in the reports, rendered as Markdown, not here.
 */
object ConsoleReporter {
    /** The findings printed per module unless `maxPrintedFindings` says otherwise. */
    const val DEFAULT_MAX_FINDINGS = 50

    /**
     * The lines of the findings of [result]: errors first, then warnings and infos, each by file and line; at most
     * [maxFindings] of them (0: all), then how many more there are of each severity. [root] is the directory the
     * paths of the findings are relative to.
     */
    fun findingLines(result: LintResult, maxFindings: Int, root: Path): List<String> {
        // Stable: the engine sorts the findings by file, line and column
        val ordered = result.findings.sortedByDescending { it.severity }
        val printed = if (maxFindings > 0) ordered.take(maxFindings) else ordered
        val lines = printed.flatMap { finding ->
            listOfNotNull("", format(finding, root), finding.hint?.let { "    Hint: ${plain(it)}" })
        }.let { if (it.isEmpty()) it else it + "" }
        val rest = ordered.drop(printed.size)
        if (rest.isEmpty()) return lines
        val bySeverity = listOf(Severity.ERROR, Severity.WARNING, Severity.INFO).mapNotNull { severity ->
            rest.count { it.severity == severity }.takeIf { it > 0 }?.let { "$it ${noun(severity, it)}" }
        }
        val remainder = "Jmix Lint: ${rest.size} more findings not printed (maxPrintedFindings = $maxFindings): " +
            "${bySeverity.joinToString(", ")}."
        return lines + remainder
    }

    /**
     * `file:line:column: SEVERITY [RuleId] message` with the file's absolute path under [root], or the target or
     * `<project>` without a file.
     */
    fun format(finding: Finding, root: Path): String {
        val where = finding.location
            ?.let { listOfNotNull(root.resolve(it.file).toAbsolutePath().normalize(), it.line, it.column) }
            ?.joinToString(":")
            ?: finding.target
            ?: "<project>"
        return "$where: ${finding.severity} [${finding.ruleId}] ${finding.message}"
    }

    /** A hint without the backticks that mark code. */
    fun plain(hint: String): String = hint.replace("`", "")

    private fun noun(severity: Severity, count: Int): String = severity.name.lowercase() + if (count == 1) "" else "s"
}
