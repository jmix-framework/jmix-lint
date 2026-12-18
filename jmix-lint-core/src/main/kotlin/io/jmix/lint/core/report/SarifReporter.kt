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
import io.jmix.lint.core.suppression.Suppression
import java.net.URI

/**
 * SARIF 2.1.0 report for CI and code-scanning tools. File URIs are relative to `%SRCROOT%`
 * (the root project directory), so reports don't depend on where the project is checked out.
 */
object SarifReporter {
    const val FILE_NAME = "jmix-lint.sarif"

    private const val SCHEMA = "https://json.schemastore.org/sarif-2.1.0.json"
    private const val SRC_ROOT = "%SRCROOT%"

    // SARIF's baselineState values
    private const val NEW = "new"
    private const val UNCHANGED = "unchanged"

    fun render(result: LintResult): String = document(listOf(run(result)))

    /** One report of the results of several modules: a run for each, with the module in its `properties`. */
    fun renderAll(results: List<LintResult>): String = document(results.map(::run))

    private fun document(runs: List<Map<String, Any?>>): String = Json.write(
        linkedMapOf<String, Any?>(
            "\$schema" to SCHEMA,
            "version" to "2.1.0",
            "runs" to runs,
        )
    )

    private fun run(result: LintResult): Map<String, Any?> {
        val ruleIndexes = result.rules.withIndex().associate { (index, rule) -> rule.id to index }
        val driver = linkedMapOf<String, Any?>(
            "name" to JmixLint.NAME,
            "version" to JmixLint.version,
            "rules" to result.rules.map { rule ->
                linkedMapOf<String, Any?>(
                    "id" to rule.id,
                    "shortDescription" to mapOf("text" to rule.name),
                    "fullDescription" to mapOf("text" to rule.description),
                    "defaultConfiguration" to mapOf("level" to rule.defaultSeverity.sarifLevel),
                )
            },
        )
        val invocation = linkedMapOf<String, Any?>(
            "executionSuccessful" to result.ruleFailures.isEmpty(),
            "toolExecutionNotifications" to result.ruleFailures.map { failure ->
                linkedMapOf<String, Any?>(
                    "level" to "error",
                    "message" to mapOf("text" to failure.message),
                    "associatedRule" to mapOf("id" to failure.ruleId),
                )
            },
            "toolConfigurationNotifications" to result.warnings.map { warning ->
                linkedMapOf<String, Any?>("level" to "warning", "message" to mapOf("text" to warning))
            },
        )
        val run = linkedMapOf<String, Any?>(
            "tool" to mapOf("driver" to driver),
            "invocations" to listOf(invocation),
            // With a baseline, each finding it compared says whether it is new
            "results" to result.findings.map { sarifResult(it, ruleIndexes[it.ruleId], baselineState(result, NEW)) } +
                result.baseline?.baselined.orEmpty().map { sarifResult(it, ruleIndexes[it.ruleId], UNCHANGED) } +
                result.suppressed.map {
                    sarifResult(it.finding, ruleIndexes[it.finding.ruleId], suppression = it.suppression)
                },
            "properties" to mapOf("module" to result.module),
        )
        return run
    }

    private fun baselineState(result: LintResult, state: String): String? = state.takeIf { result.baseline != null }

    private fun sarifResult(
        finding: Finding,
        ruleIndex: Int?,
        baselineState: String? = null,
        suppression: Suppression? = null,
    ): Map<String, Any?> = linkedMapOf(
        "ruleId" to finding.ruleId,
        "ruleIndex" to ruleIndex,
        "level" to finding.severity.sarifLevel,
        "message" to mapOf("text" to finding.message),
        "locations" to sarifLocation(finding)?.let { listOf(it) },
        "baselineState" to baselineState,
        "properties" to finding.hint?.let { mapOf("hint" to it) },
        "suppressions" to suppression?.let { listOf(linkedMapOf("kind" to it.kind, "justification" to it.marker)) },
    )

    private fun sarifLocation(finding: Finding): Map<String, Any?>? {
        val physical = finding.location?.let { location ->
            linkedMapOf<String, Any?>(
                "artifactLocation" to mapOf("uri" to toUri(location.file), "uriBaseId" to SRC_ROOT),
                "region" to location.line?.let { line ->
                    linkedMapOf<String, Any?>("startLine" to line, "startColumn" to location.column)
                },
            )
        }
        val logical = finding.target?.let { listOf(mapOf("fullyQualifiedName" to it)) }
        if (physical == null && logical == null) return null
        return linkedMapOf("physicalLocation" to physical, "logicalLocations" to logical)
    }

    private fun toUri(relativePath: String): String = URI(null, null, relativePath, null).toASCIIString()
}
