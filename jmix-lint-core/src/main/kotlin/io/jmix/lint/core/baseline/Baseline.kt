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

package io.jmix.lint.core.baseline

import io.jmix.lint.core.Finding
import io.jmix.lint.core.JmixLint
import io.jmix.lint.core.LintResult
import io.jmix.lint.core.ReportPaths
import io.jmix.lint.core.report.Json

/**
 * A finding as a baseline file records it. Its line only tells apart findings that are otherwise the same: lines
 * move as the code around them changes.
 *
 * @property file path relative to the module's directory, so that a baseline matches whether the module is checked
 * from its own build or from a composite that includes it, where the reports' paths start with more directories
 */
data class BaselineEntry(
    val ruleId: String,
    val file: String?,
    val message: String,
    val target: String? = null,
    val line: Int? = null,
)

/**
 * How the findings of a run compare with a baseline.
 *
 * @property baselined findings that the baseline records; they are reported apart and never fail the build
 * @property fixed entries of the baseline that no finding matches any more
 */
data class BaselineResult(
    val baselined: List<Finding>,
    val fixed: List<BaselineEntry>,
)

/**
 * A baseline records the findings a module has at one point, so that later runs report only the findings added
 * since. A team commits one to check an existing project and fail only on new problems; an agent records one when
 * it starts a task, to see only the problems it adds.
 *
 * A finding matches an entry of the baseline with the same rule, file, message and target. The target is compared
 * without what changes when code elsewhere is edited ([stableTarget]): line numbers (XML elements and lambdas are
 * named with their line, as in `menu.xml#icon@6`) and the numbers compilers give lambdas. Lines aren't part of the
 * key, so a finding still matches when lines are added above it.
 *
 * Among findings and entries with the same key, those with the same target and then the nearest lines are paired
 * first. A finding beyond the number of entries with its key is new; an entry beyond the number of findings is
 * fixed. Which of several findings with one key is new can't be told then: those reported as new say so in their
 * hint. A finding whose message changed, or of a field, method or file that was renamed, is new. So is one whose
 * message a new version of Jmix Lint rewords: the baseline is recorded again then.
 */
object Baseline {
    const val FILE_NAME = "jmix-lint-baseline.json"

    /** The version of the file format. */
    const val FORMAT = 1

    private val LINE_IN_TARGET = Regex("""@\d+(?![\w$])""")
    private val JAVA_LAMBDA = Regex("""lambda\$([^$#@:.]+)(\$[0-9a-f]+)+""")
    private val KOTLIN_LAMBDA = Regex("""\${'$'}lambda[$-]\d+(\$\d+)*""")

    /**
     * The baseline file of the findings of [result], those that a baseline already applied to it reports apart
     * included; suppressed findings aside. Paths are relative to [moduleDir], the module's directory as the reports'
     * paths start with it.
     */
    fun render(result: LintResult, moduleDir: String = ""): String {
        val findings = (result.findings + result.baseline?.baselined.orEmpty()).sortedWith(
            compareBy({ it.location?.file ?: "" }, { it.location?.line ?: 0 }, { it.ruleId }, { it.message })
        )
        return Json.write(
            linkedMapOf<String, Any?>(
                "format" to FORMAT,
                "tool" to linkedMapOf("name" to JmixLint.NAME, "version" to JmixLint.version),
                "module" to result.module,
                "findings" to findings.map { finding ->
                    linkedMapOf<String, Any?>(
                        "ruleId" to finding.ruleId,
                        "file" to finding.location?.file?.let { withoutModuleDir(it, moduleDir) },
                        "line" to finding.location?.line,
                        "target" to finding.target,
                        "message" to finding.message,
                    )
                },
            )
        )
    }

    /**
     * [result] with the findings that [entries] record moved to [LintResult.baseline]: its findings are the new
     * ones. The entries' paths are relative to [moduleDir], as [render] writes them.
     */
    fun apply(result: LintResult, entries: List<BaselineEntry>, moduleDir: String = ""): LintResult {
        val findings = result.findings + result.baseline?.baselined.orEmpty()
        // The reports' paths start with the module's directory
        @Suppress("NAME_SHADOWING")
        val entries = if (moduleDir.isEmpty()) {
            entries
        } else {
            entries.map { entry -> entry.copy(file = entry.file?.let { withModuleDir(it, moduleDir) }) }
        }
        val findingMatched = BooleanArray(findings.size)
        val entryUsed = BooleanArray(entries.size)
        val notes = HashMap<Int, String>()
        val entriesByKey = entries.indices.groupBy { key(entries[it]) }
        for ((key, findingIndexes) in findings.indices.groupBy { key(findings[it]) }) {
            val entryIndexes = entriesByKey[key] ?: continue
            pair(findings, entries, findingIndexes, entryIndexes, findingMatched, entryUsed)
            if (findingIndexes.size > entryIndexes.size) {
                val where = key.target ?: key.file ?: "<project>"
                val note = "The baseline records ${entryIndexes.size} of the ${findingIndexes.size} findings with this " +
                    "message in `$where`; which of them are new can't be told."
                findingIndexes.forEach { notes[it] = note }
            }
        }
        return result.copy(
            findings = findings.indices.filterNot { findingMatched[it] }.map { index ->
                val note = notes[index] ?: return@map findings[index]
                findings[index].copy(hint = listOfNotNull(findings[index].hint, note).joinToString(" "))
            },
            baseline = BaselineResult(
                baselined = findings.filterIndexed { index, _ -> findingMatched[index] },
                fixed = entries.filterIndexed { index, _ -> !entryUsed[index] },
            ),
        )
    }

    private data class Key(val ruleId: String, val file: String?, val message: String, val target: String?)

    private fun key(finding: Finding) =
        Key(finding.ruleId, finding.location?.file, finding.message, finding.target?.let(::stableTarget))

    private fun key(entry: BaselineEntry) = Key(entry.ruleId, entry.file, entry.message, entry.target?.let(::stableTarget))

    /** Pairs findings and entries with one key, the closest first: the same target, then the nearest lines. */
    private fun pair(
        findings: List<Finding>,
        entries: List<BaselineEntry>,
        findingIndexes: List<Int>,
        entryIndexes: List<Int>,
        findingMatched: BooleanArray,
        entryUsed: BooleanArray,
    ) {
        val candidates = findingIndexes.flatMap { finding -> entryIndexes.map { entry -> finding to entry } }
            .sortedWith(
                compareBy(
                    { (finding, entry) -> if (findings[finding].target == entries[entry].target) 0 else 1 },
                    { (finding, entry) -> lineDistance(findings[finding], entries[entry]) },
                )
            )
        for ((finding, entry) in candidates) {
            if (findingMatched[finding] || entryUsed[entry]) continue
            findingMatched[finding] = true
            entryUsed[entry] = true
        }
    }

    private fun lineDistance(finding: Finding, entry: BaselineEntry): Int {
        val line = finding.location?.line
        val entryLine = entry.line
        return if (line == null || entryLine == null) Int.MAX_VALUE else Math.abs(line - entryLine)
    }

    /**
     * The target without what changes when code elsewhere in the file is edited: line numbers, as in
     * `menu.xml#icon@6`, and the numbers that compilers give lambdas in the order they are written: javac's
     * `lambda$setup$0` and `lambda$setup$1f1cf46b$2` (a serializable one), Kotlin's `setup$lambda$0` and
     * `setup$lambda-0`. The method the lambda is written in stays.
     */
    internal fun stableTarget(target: String): String = target
        .replace(LINE_IN_TARGET, "")
        .replace(KOTLIN_LAMBDA, "\\\$lambda")
        .replace(JAVA_LAMBDA, "lambda\\$$1")

    private fun withoutModuleDir(file: String, moduleDir: String): String =
        if (moduleDir.isEmpty() || ReportPaths.isAbsolute(file)) file
        else ReportPaths.relativize(moduleDir, file) ?: file

    private fun withModuleDir(file: String, moduleDir: String): String =
        if (ReportPaths.isAbsolute(file)) file else ReportPaths.normalize("$moduleDir/$file")
}
