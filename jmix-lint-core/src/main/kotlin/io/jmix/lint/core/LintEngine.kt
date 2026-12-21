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

package io.jmix.lint.core

import io.jmix.lint.core.baseline.BaselineResult
import io.jmix.lint.core.suppression.InSourceSuppressions
import io.jmix.lint.core.suppression.SuppressedFinding

data class RuleFailure(
    val ruleId: String,
    val message: String,
)

/**
 * @property findings findings to report
 * @property suppressed findings that a marker in the source suppresses; they are reported apart and
 * never fail the build
 * @property warnings problems with the configuration, such as an unknown rule id in `disabledRules`
 * @property module Gradle path of the checked module, e.g. `:core`
 * @property baseline how the findings compare with a baseline, if one was applied ([io.jmix.lint.core.baseline.Baseline]);
 * [findings] are then the new ones
 */
data class LintResult(
    val rules: List<RuleInfo>,
    val findings: List<Finding>,
    val ruleFailures: List<RuleFailure>,
    val module: String = ":",
    val suppressed: List<SuppressedFinding> = emptyList(),
    val warnings: List<String> = emptyList(),
    val baseline: BaselineResult? = null,
) {
    fun count(severity: Severity): Int = findings.count { it.severity == severity }

    fun findingsAtLeast(severity: Severity): List<Finding> = findings.filter { it.severity >= severity }
}

class LintEngine(private val rules: List<Rule>) {

    fun run(context: LintContext, disabledRules: Set<String> = emptySet()): LintResult {
        val knownIds = rules.map { it.info.id }.toSet()
        val warnings = disabledRules.filter { it !in knownIds }.sorted()
            .map { "Unknown rule id '$it' in disabledRules" }
        val activeRules = rules.filter { it.info.id !in disabledRules }
        val findings = mutableListOf<Finding>()
        val failures = mutableListOf<RuleFailure>()
        for (rule in activeRules) {
            try {
                findings += rule.check(context)
            } catch (e: Throwable) {
                // Errors too: a stack overflow on a deeply nested file or a class that can't be linked stops
                // one rule, not the run
                failures += RuleFailure(rule.info.id, e.toString())
            }
        }
        // The same statement can be found several times: javac copies a finally block into every path
        // that leaves the try block.
        val unique = findings.distinct().sortedWith(FINDING_ORDER)
        val suppressions = InSourceSuppressions(context)
        val reported = mutableListOf<Finding>()
        val suppressed = mutableListOf<SuppressedFinding>()
        for (finding in unique) {
            val suppression = try {
                suppressions.find(finding)
            } catch (e: Throwable) {
                // A file that can't be read suppresses nothing
                null
            }
            if (suppression == null) reported += finding else suppressed += SuppressedFinding(finding, suppression)
        }
        return LintResult(activeRules.map { it.info }, reported, failures, context.module, suppressed, warnings)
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
