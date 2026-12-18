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

/** The results of several modules as one, as `jmixLintAll` reports them at the root of a build or a composite. */
object CombinedResults {

    /**
     * One result with the findings of every module, sorted by file and line across them, the rules each module ran
     * once, and its rule failures and configuration warnings. Without the modules' baselines: their counts are
     * reported per module.
     */
    fun merge(results: List<LintResult>, module: String): LintResult = LintResult(
        rules = results.flatMap { it.rules }.distinctBy { it.id },
        findings = byPosition(results.flatMap { result -> result.findings.map { result.module to it } }).map { it.second },
        ruleFailures = results.flatMap { it.ruleFailures },
        module = module,
        suppressed = results.flatMap { it.suppressed },
        warnings = results.flatMap { it.warnings },
    )

    /** Findings with their modules, by file, line and column, as the engine sorts those of one module. */
    fun byPosition(findings: List<Pair<String, Finding>>): List<Pair<String, Finding>> = findings.sortedWith(
        compareBy(
            { it.second.location?.file ?: "" },
            { it.second.location?.line ?: 0 },
            { it.second.location?.column ?: 0 },
            { it.second.ruleId },
            { it.second.message },
        )
    )
}
