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
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import java.nio.file.Files

/**
 * [JmixLintTask] for all modules of a build and of the builds it includes, at its root: applies each module's
 * baseline, writes one JSON and one SARIF report, prints one list of findings within one `maxPrintedFindings`, and
 * fails once. It depends only on the analyses ([JmixLintAnalyzeAllTask]), which don't fail on findings, so a
 * module's findings never keep it from reporting the others.
 */
@UntrackedTask(because = "Prints the findings on every run")
abstract class JmixLintAllTask : DefaultTask() {

    /** The result of [JmixLintAnalyzeAllTask]. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val analysisResult: RegularFileProperty

    /** The build-tree path of the root project, the report's `module`. */
    @get:Input
    abstract val modulePath: Property<String>

    @get:Input
    abstract val failOnSeverity: Property<Severity>

    @get:Input
    abstract val ignoreFailures: Property<Boolean>

    /** The most findings printed, of all modules together; 0 prints all. */
    @get:Input
    abstract val maxPrintedFindings: Property<Int>

    @get:OutputDirectory
    abstract val reportsDir: DirectoryProperty

    @TaskAction
    fun report() {
        val modules = LintFiles.readAll(analysisResult.get().asFile.toPath())
        val results = modules.map { module ->
            val baseline = module.baseline
            when {
                baseline != null && Files.exists(baseline) ->
                    Baseline.apply(module.result, LintFiles.readBaseline(baseline), module.moduleDir)
                baseline != null && module.baselineRequired -> throw GradleException(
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
        ConsoleReporter.findingLines(all, maxPrintedFindings.get(), reportFile.toString()).forEach { logger.lifecycle(it) }
        results.forEach { result ->
            result.ruleFailures.forEach { logger.warn("Jmix Lint rule ${it.ruleId} failed in ${result.module}: ${it.message}") }
        }
        logger.lifecycle(summary(results, all, reportFile.toString()))
        modules.zip(results).forEach { (module, result) ->
            val fixed = result.baseline?.fixed.orEmpty().size
            if (fixed > 0) {
                logger.lifecycle(
                    "Jmix Lint: $fixed finding(s) of the baseline ${module.baseline} are no longer found. " +
                        "Run jmixLintBaselineAll to update it."
                )
            }
        }

        val threshold = failOnSeverity.get()
        val failing = all.findings.count { it.severity >= threshold }
        if (failing > 0) {
            val problems = "Jmix Lint found $failing problem(s) with severity $threshold or higher"
            if (ignoreFailures.get()) {
                logger.warn("$problems; not failing because ignoreFailures = true. See $reportFile")
            } else {
                throw GradleException("$problems. See $reportFile")
            }
        }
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
