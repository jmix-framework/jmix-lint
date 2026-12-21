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

import io.jmix.lint.core.LintResult
import io.jmix.lint.core.Severity
import io.jmix.lint.core.baseline.Baseline
import io.jmix.lint.core.report.CombinedResults
import io.jmix.lint.core.report.ConsoleReporter
import io.jmix.lint.core.report.JsonReporter
import io.jmix.lint.core.report.SarifReporter
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.api.tasks.options.Option
import java.nio.file.Files
import java.nio.file.Path

/**
 * [JmixLintTask] for all modules of a build and of the builds it includes, at its root: applies each module's
 * baseline, writes one JSON and one SARIF report, prints one list of findings within one `maxPrintedFindings`, and
 * fails once. It depends only on the analyses ([JmixLintAnalyzeBuildTask]), which don't fail on findings, so a
 * module's findings never keep it from reporting the others.
 *
 * Its options are those of [JmixLintTask]; `--baseline` names a file in each module.
 */
@UntrackedTask(because = "Prints the findings on every run")
abstract class JmixLintAllTask : DefaultTask() {

    /** The result of [JmixLintAnalyzeBuildTask]. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val analysisResult: RegularFileProperty

    /** The build-tree path of the root project, the report's `module`. */
    @get:Input
    abstract val modulePath: Property<String>

    @get:Option(option = "fail-on-severity", description = JmixLintTask.FAIL_ON_SEVERITY_OPTION)
    @get:Input
    abstract val failOnSeverity: Property<Severity>

    @get:Option(option = "ignore-failures", description = JmixLintTask.IGNORE_FAILURES_OPTION)
    @get:Input
    abstract val ignoreFailures: Property<Boolean>

    /** The most findings printed, of all modules together; 0 prints all. */
    @get:Input
    abstract val maxPrintedFindings: Property<Int>

    @Option(option = "max-printed-findings", description = JmixLintTask.MAX_PRINTED_FINDINGS_OPTION)
    fun useMaxPrintedFindings(value: String) {
        maxPrintedFindings.set(JmixLintPlugin.parseCount(value, "--max-printed-findings"))
    }

    /** The baseline file of every module, relative to its directory, in place of the one each module sets. */
    @get:Option(option = "baseline", description = BASELINE_OPTION)
    @get:Input
    @get:Optional
    abstract val baselinePath: Property<String>

    /** The root directory of the outermost build, to which the modules' directories are relative. */
    @get:Internal
    abstract val treeRootDirectory: Property<String>

    /** The path of this task and of the [JmixLintRulesTask] of its project, which a failure names. */
    @get:Internal
    abstract val taskPath: Property<String>

    @get:Internal
    abstract val rulesTaskPath: Property<String>

    @get:OutputDirectory
    abstract val reportsDir: DirectoryProperty

    @TaskAction
    fun report() {
        val modules = LintFiles.readAll(analysisResult.get().asFile.toPath())
        val baselines = modules.map { module -> baseline(module) }
        val results = modules.zip(baselines).map { (module, baseline) ->
            when {
                baseline != null && Files.exists(baseline) ->
                    Baseline.apply(module.result, LintFiles.readBaseline(baseline), module.moduleDir)
                baseline != null && (module.baselineRequired || baselinePath.isPresent) -> throw GradleException(
                    "Jmix Lint baseline $baseline of ${module.result.module} not found. " +
                        "Create it with jmixLintBaselineAll, with the same settings."
                )
                else -> module.result
            }
        }

        val reportsPath = reportsDir.get().asFile.toPath()
        Files.createDirectories(reportsPath)
        val reportFile = reportsPath.resolve(JsonReporter.FILE_NAME)
        Files.writeString(reportFile, JsonReporter.renderAll(results, modulePath.get()))
        Files.writeString(reportsPath.resolve(SarifReporter.FILE_NAME), SarifReporter.renderAll(results))

        val all = CombinedResults.merge(results, modulePath.get())
        results.forEach { result -> result.warnings.forEach { logger.warn("Jmix Lint ${result.module}: $it") } }
        ConsoleReporter.findingLines(all, maxPrintedFindings.get(), Path.of(treeRootDirectory.get())).forEach { logger.lifecycle(it) }
        results.forEach { result ->
            result.ruleFailures.forEach { logger.warn("Jmix Lint rule ${it.ruleId} failed in ${result.module}: ${it.message}") }
        }
        val threshold = failOnSeverity.get()
        val failing = all.findings.count { it.severity >= threshold }
        // At the quiet level when findings reach failOnSeverity, as jmixLint prints it: -q doesn't hide the report
        val summary = summary(results, all, JmixLintTask.link(reportFile))
        if (failing > 0) logger.quiet(summary) else logger.lifecycle(summary)
        baselines.zip(results).forEach { (baseline, result) ->
            val fixed = result.baseline?.fixed.orEmpty().size
            if (fixed > 0) {
                logger.lifecycle(
                    "Jmix Lint: $fixed finding(s) of the baseline ${baseline?.let { JmixLintTask.link(it) }} are no longer found. " +
                        "Run jmixLintBaselineAll to update it."
                )
            }
        }

        if (failing > 0) {
            val problems = "Jmix Lint found $failing problem(s) with severity $threshold or higher"
            val more = JmixLintTask.moreAbout(rulesTaskPath.get(), taskPath.get())
            if (ignoreFailures.get()) {
                logger.warn("$problems; not failing because ignoreFailures = true.\n$more")
            } else {
                throw GradleException("$problems.\n$more")
            }
        }
    }

    /** The module's baseline file: the one [baselinePath] names in its directory, else the one it sets. */
    private fun baseline(module: LintFiles.ModuleAnalysis): Path? =
        baselinePath.orNull?.let { Path.of(treeRootDirectory.get(), module.moduleDir).resolve(it) } ?: module.baseline

    internal companion object {
        const val BASELINE_OPTION = "A baseline file of each module, relative to the module's directory: the " +
            "findings it records aren't reported. It must exist; jmixLintBaselineAll --baseline writes them. For this " +
            "run: overrides the Gradle property jmixLint.baseline and baseline in jmixLint { } of every module; " +
            "without either, jmix-lint-baseline.json of a module if it exists."
    }

    private fun summary(results: List<LintResult>, all: LintResult, report: String): String {
        val baselined = if (results.any { it.baseline != null }) {
            ", ${results.sumOf { it.baseline?.baselined?.size ?: 0 }} in baseline"
        } else {
            ""
        }
        val suppressed = if (all.suppressed.isNotEmpty()) ", ${all.suppressed.size} suppressed" else ""
        val modules = if (results.size == 1) "1 module" else "${results.size} modules"
        return "Jmix Lint: $modules, ${all.rules.size} rules, ${all.count(Severity.ERROR)} errors, " +
            "${all.count(Severity.WARNING)} warnings, ${all.count(Severity.INFO)} infos$baselined$suppressed. Report: $report"
    }
}
