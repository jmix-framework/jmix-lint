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
import java.nio.file.Files

/**
 * Applies the baseline to the result of [JmixLintAnalyzeTask], writes the JSON and SARIF reports, prints the
 * findings and fails the build when new ones are severe enough.
 *
 * It runs every time. The analysis is cached, and a task that is up to date or comes from the build cache prints
 * nothing: in one task, the findings would show on the first run only, and the following runs would look clean.
 * The baseline and the failure settings aren't inputs of the analysis, so changing them doesn't repeat it.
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

    /** The module's directory, with which the reports' paths start and the baseline's don't. */
    @get:Input
    abstract val moduleDirectory: Property<String>

    @get:Input
    abstract val failOnSeverity: Property<Severity>

    @get:Input
    abstract val ignoreFailures: Property<Boolean>

    /** The most findings printed; 0 prints all. */
    @get:Input
    abstract val maxPrintedFindings: Property<Int>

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
        ConsoleReporter.findingLines(result, maxPrintedFindings.get(), reportFile.toString()).forEach { logger.lifecycle(it) }
        result.ruleFailures.forEach { logger.warn("Jmix Lint rule ${it.ruleId} failed: ${it.message}") }
        val baselined = result.baseline?.let { ", ${it.baselined.size} in baseline" }.orEmpty()
        val suppressed = if (result.suppressed.isNotEmpty()) ", ${result.suppressed.size} suppressed" else ""
        logger.lifecycle(
            "Jmix Lint: ${result.rules.size} rules, ${result.count(Severity.ERROR)} errors, " +
                "${result.count(Severity.WARNING)} warnings, ${result.count(Severity.INFO)} infos$baselined$suppressed. " +
                "Report: $reportFile"
        )
        val fixed = result.baseline?.fixed.orEmpty().size
        if (fixed > 0) {
            logger.lifecycle(
                "Jmix Lint: $fixed finding(s) of the baseline $baseline are no longer found. " +
                    "Run jmixLintBaseline to update it."
            )
        }

        val threshold = failOnSeverity.get()
        val failing = result.findings.count { it.severity >= threshold }
        if (failing > 0) {
            val problems = "Jmix Lint found $failing problem(s) with severity $threshold or higher"
            // Says that failOnSeverity matched, which a successful build otherwise hides
            if (ignoreFailures.get()) {
                logger.warn("$problems; not failing because ignoreFailures = true. See $reportFile")
            } else {
                throw GradleException("$problems. See $reportFile")
            }
        }
    }
}
