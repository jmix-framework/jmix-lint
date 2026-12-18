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

package io.jmix.lint.gradle

import groovy.json.JsonException
import groovy.json.JsonSlurper
import io.jmix.lint.core.BuiltInRules
import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintResult
import io.jmix.lint.core.Location
import io.jmix.lint.core.RuleFailure
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.baseline.Baseline
import io.jmix.lint.core.baseline.BaselineEntry
import io.jmix.lint.core.suppression.SuppressedFinding
import io.jmix.lint.core.suppression.Suppression
import org.gradle.api.GradleException
import java.nio.file.Files
import java.nio.file.Path

/**
 * Reads the files the tasks pass to each other: the result of [JmixLintAnalyzeTask], in the format of the JSON
 * report, and baseline files. Groovy's JSON parser comes with Gradle, so the plugin needs no JSON library of its own.
 */
internal object LintFiles {

    /** Reads what `JsonReporter` wrote. */
    fun readResult(file: Path): LintResult = toResult(parse(file))

    /**
     * A module's analysis as [JmixLintAnalyzeBuildTask] merges it: its result, its directory, and its baseline file
     * and whether that must exist.
     */
    class ModuleAnalysis(val result: LintResult, val moduleDir: String, val baseline: Path?, val baselineRequired: Boolean)

    /** Reads what [JmixLintAnalyzeBuildTask] wrote. */
    fun readAll(file: Path): List<ModuleAnalysis> = parse(file).objects("modules").map { module ->
        ModuleAnalysis(
            result = toResult(module["analysis"] as? Map<*, *> ?: emptyMap<String, Any>()),
            moduleDir = module.string("moduleDir").orEmpty(),
            baseline = module.string("baseline")?.let { Path.of(it) },
            baselineRequired = module["baselineRequired"] == true,
        )
    }

    private fun toResult(json: Map<*, *>): LintResult {
        val rules = BuiltInRules.all.associateBy({ it.info.id }, { it.info })
        return LintResult(
            rules = (json["rules"] as? List<*>).orEmpty().filterIsInstance<String>()
                .map { id -> rules[id] ?: RuleInfo(id, id, id) },
            findings = json.objects("findings").map { it.finding() },
            ruleFailures = json.objects("ruleFailures").map {
                RuleFailure(it.string("ruleId").orEmpty(), it.string("message").orEmpty())
            },
            module = json.string("module") ?: ":",
            suppressed = json.objects("suppressed").map { suppressed ->
                val suppression = suppressed["suppression"] as? Map<*, *> ?: emptyMap<String, Any>()
                SuppressedFinding(
                    suppressed.finding(),
                    Suppression(suppression.string("kind").orEmpty(), suppression.string("marker").orEmpty()),
                )
            },
            warnings = json.objects("warnings").mapNotNull { it.string("message") },
        )
    }

    /** Reads what `Baseline.render` wrote. */
    fun readBaseline(file: Path): List<BaselineEntry> {
        val json = try {
            parse(file)
        } catch (e: JsonException) {
            throw GradleException("Jmix Lint baseline $file isn't valid JSON: ${e.message}", e)
        }
        val format = (json["format"] as? Number)?.toInt()
        if (format == null || json["findings"] !is List<*>) {
            throw GradleException("$file isn't a Jmix Lint baseline. Create it with jmixLintBaseline.")
        }
        if (format > Baseline.FORMAT) {
            throw GradleException("Jmix Lint baseline $file was written by a newer version of Jmix Lint")
        }
        return json.objects("findings").map {
            BaselineEntry(
                ruleId = it.string("ruleId").orEmpty(),
                file = it.string("file"),
                message = it.string("message").orEmpty(),
                target = it.string("target"),
                line = it.int("line"),
            )
        }
    }

    /** A JSON object, such as a result to merge into another file as it is. */
    fun parse(file: Path): Map<*, *> =
        JsonSlurper().parseText(Files.readString(file)) as? Map<*, *> ?: throw JsonException("not a JSON object")

    private fun Map<*, *>.finding() = Finding(
        ruleId = string("ruleId").orEmpty(),
        severity = Severity.valueOf(string("severity") ?: Severity.WARNING.name),
        message = string("message").orEmpty(),
        location = string("file")?.let { Location(it, int("line"), int("column")) },
        target = string("target"),
        hint = string("hint"),
    )

    fun Map<*, *>.objects(key: String): List<Map<*, *>> =
        (this[key] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()

    fun Map<*, *>.string(key: String): String? = this[key] as? String

    private fun Map<*, *>.int(key: String): Int? = (this[key] as? Number)?.toInt()
}
