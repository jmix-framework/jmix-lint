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

import io.jmix.lint.core.Severity
import io.jmix.lint.core.baseline.Baseline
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
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.api.tasks.options.Option
import java.nio.file.Files
import java.nio.file.Path

/**
 * Applies the baseline to the result of [JmixLintAnalyzeTask], writes the JSON and SARIF reports, prints the
 * findings and fails the build when new ones are severe enough.
 *
 * It runs every time. The analysis is cached, and a task that is up to date or comes from the build cache prints
 * nothing: in one task, the findings would show on the first run only, and the following runs would look clean.
 * The baseline and the failure settings aren't inputs of the analysis, so changing them doesn't repeat it.
 *
 * The settings for one run are also command-line options, which `help --task jmixLint` lists, and which take
 * precedence over the Gradle properties and the extension.
 */
@UntrackedTask(because = "Prints the findings on every run")
abstract class JmixLintTask : DefaultTask() {

    /** The result of [JmixLintAnalyzeTask]. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val analysisResult: RegularFileProperty

    /**
     * The baseline, applied when the file exists. Not an input: [JmixLintBaselineTask] writes it, and this task
     * only has to run after that one.
     */
    @get:Internal
    abstract val baselineFile: RegularFileProperty

    /** True if [baselineFile] was set rather than the default: then the file must exist. */
    @get:Internal
    abstract val baselineRequired: Property<Boolean>

    /** The module's project directory, against which [useBaseline] resolves its path. */
    @get:Internal
    abstract val projectDirectory: DirectoryProperty

    /** The path of this task and of the module's [JmixLintRulesTask], which a failure names. */
    @get:Internal
    abstract val taskPath: Property<String>

    @get:Internal
    abstract val rulesTaskPath: Property<String>

    /** The root directory of the outermost build, to which the paths of findings are relative. */
    @get:Internal
    abstract val treeRootDirectory: Property<String>

    /** The module's directory, with which the reports' paths start and the baseline's don't. */
    @get:Input
    abstract val moduleDirectory: Property<String>

    @get:Option(option = "fail-on-severity", description = FAIL_ON_SEVERITY_OPTION)
    @get:Input
    abstract val failOnSeverity: Property<Severity>

    @get:Option(option = "ignore-failures", description = IGNORE_FAILURES_OPTION)
    @get:Input
    abstract val ignoreFailures: Property<Boolean>

    /** The most findings printed; 0 prints all. */
    @get:Input
    abstract val maxPrintedFindings: Property<Int>

    @Option(option = "max-printed-findings", description = MAX_PRINTED_FINDINGS_OPTION)
    fun useMaxPrintedFindings(value: String) {
        maxPrintedFindings.set(JmixLintPlugin.parseCount(value, "--max-printed-findings"))
    }

    @Option(option = "baseline", description = BASELINE_OPTION)
    fun useBaseline(path: String) {
        baselineFile.set(projectDirectory.file(path))
        baselineRequired.set(true)
    }

    @get:OutputDirectory
    abstract val reportsDir: DirectoryProperty

    @TaskAction
    fun report() {
        var result = LintFiles.readResult(analysisResult.get().asFile.toPath())
        val baseline = baselineFile.orNull?.asFile?.toPath()
        if (baseline != null && Files.exists(baseline)) {
            result = Baseline.apply(result, LintFiles.readBaseline(baseline), moduleDirectory.get())
        } else if (baseline != null && baselineRequired.get()) {
            throw GradleException(
                "Jmix Lint baseline $baseline not found. Create it with jmixLintBaseline, with the same settings."
            )
        }

        val reportsPath = reportsDir.get().asFile.toPath()
        Files.createDirectories(reportsPath)
        val reportFile = reportsPath.resolve(JsonReporter.FILE_NAME)
        Files.writeString(reportFile, JsonReporter.render(result))
        Files.writeString(reportsPath.resolve(SarifReporter.FILE_NAME), SarifReporter.render(result))

        result.warnings.forEach { logger.warn("Jmix Lint: $it") }
        ConsoleReporter.findingLines(result, maxPrintedFindings.get(), Path.of(treeRootDirectory.get())).forEach { logger.lifecycle(it) }
        result.ruleFailures.forEach { logger.warn("Jmix Lint rule ${it.ruleId} failed: ${it.message}") }
        val baselined = result.baseline?.let { ", ${it.baselined.size} in baseline" }.orEmpty()
        val suppressed = if (result.suppressed.isNotEmpty()) ", ${result.suppressed.size} suppressed" else ""
        val threshold = failOnSeverity.get()
        val failing = result.findings.count { it.severity >= threshold }
        summary(
            failing,
            "Jmix Lint: ${result.rules.size} rules, ${result.count(Severity.ERROR)} errors, " +
                "${result.count(Severity.WARNING)} warnings, ${result.count(Severity.INFO)} infos$baselined$suppressed. " +
                "Report: ${link(reportFile)}",
        )
        val fixed = result.baseline?.fixed.orEmpty().size
        if (fixed > 0) {
            logger.lifecycle(
                "Jmix Lint: $fixed finding(s) of the baseline ${link(baseline!!)} are no longer found. " +
                    "Run jmixLintBaseline to update it."
            )
        }

        if (failing > 0) {
            val problems = "Jmix Lint found $failing problem(s) with severity $threshold or higher"
            val more = moreAbout(rulesTaskPath.get(), taskPath.get())
            // Says that failOnSeverity matched, which a successful build otherwise hides
            if (ignoreFailures.get()) {
                logger.warn("$problems; not failing because ignoreFailures = true.\n$more")
            } else {
                throw GradleException("$problems.\n$more")
            }
        }
    }

    /**
     * Prints the summary line, which names the report: at the quiet level when [failing] findings reach
     * `failOnSeverity`, so that `-q`, which agents use to keep Gradle's output short, doesn't hide where the findings
     * are; the failure doesn't repeat the report.
     */
    private fun summary(failing: Int, line: String) {
        if (failing > 0) logger.quiet(line) else logger.lifecycle(line)
    }

    internal companion object {
        const val FAIL_ON_SEVERITY_OPTION = "Fails the build on new findings of this severity or higher. For this run: " +
            "overrides the Gradle property jmixLint.failOnSeverity and failOnSeverity in jmixLint { }, default ERROR."
        const val IGNORE_FAILURES_OPTION = "Only warns about the findings that would fail the build. For this run: " +
            "overrides the Gradle property jmixLint.ignoreFailures and ignoreFailures in jmixLint { }."
        const val MAX_PRINTED_FINDINGS_OPTION = "The most findings printed, 0 for all; the reports have all of them. " +
            "For this run: overrides the Gradle property jmixLint.maxPrintedFindings and maxPrintedFindings in " +
            "jmixLint { }, default 50."

        private const val BASELINE_OPTION = "A baseline file, relative to the module's directory: the findings it " +
            "records aren't reported. It must exist; jmixLintBaseline --baseline writes it. For this run: overrides " +
            "the Gradle property jmixLint.baseline and baseline in jmixLint { }; without either, " +
            "jmix-lint-baseline.json if it exists."

        /**
         * [file] as the console names it: a `file://` URL, which IntelliJ's Run window and terminal link; they don't
         * link a path without a line number, absolute or not.
         */
        fun link(file: Path): String = file.toAbsolutePath().normalize().toUri().toString()

        /** Where to learn more, as the last line of a failure: the rules task and this task's options. */
        fun moreAbout(rulesTaskPath: String, taskPath: String): String =
            "About a rule: ./gradlew $rulesTaskPath --rule <id>. Options of this task: ./gradlew help --task $taskPath"
    }
}
