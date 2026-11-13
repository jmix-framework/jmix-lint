package io.jmix.lint.gradle

import groovy.json.JsonSlurper
import io.jmix.lint.core.Finding
import io.jmix.lint.core.Location
import io.jmix.lint.core.RuleFailure
import io.jmix.lint.core.Severity
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import java.nio.file.Files
import java.nio.file.Path

/**
 * Prints the findings of [JmixLintAnalyzeTask] and fails the build when they are severe enough.
 *
 * It runs every time. The analysis is cached, and a task that is up to date or comes from the build
 * cache prints nothing: in one task, the findings would show on the first run only, and the following
 * runs would look clean.
 */
@UntrackedTask(because = "Prints the findings on every run")
abstract class JmixLintTask : DefaultTask() {

    /** The JSON report written by [JmixLintAnalyzeTask]. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val jsonReport: RegularFileProperty

    @get:Input
    abstract val failOnSeverity: Property<Severity>

    @get:Input
    abstract val ignoreFailures: Property<Boolean>

    @TaskAction
    fun report() {
        val reportFile = jsonReport.get().asFile.toPath()
        val report = read(reportFile)

        report.warnings.forEach { logger.warn("Jmix Lint: $it") }
        report.findings.forEach { logger.lifecycle(format(it)) }
        report.ruleFailures.forEach { logger.warn("Jmix Lint rule ${it.ruleId} failed: ${it.message}") }
        val suppressed = if (report.suppressedCount > 0) ", ${report.suppressedCount} suppressed" else ""
        logger.lifecycle(
            "Jmix Lint: ${report.ruleCount} rules, ${report.count(Severity.ERROR)} errors, " +
                "${report.count(Severity.WARNING)} warnings, ${report.count(Severity.INFO)} infos$suppressed. " +
                "Report: $reportFile"
        )

        val threshold = failOnSeverity.get()
        val failing = report.findings.count { it.severity >= threshold }
        if (failing > 0 && !ignoreFailures.get()) {
            throw GradleException(
                "Jmix Lint found $failing problem(s) with severity $threshold or higher. See $reportFile"
            )
        }
    }

    private fun format(finding: Finding): String {
        val where = finding.location
            ?.let { listOfNotNull(it.file, it.line, it.column).joinToString(":") }
            ?: finding.target
            ?: "<project>"
        return "$where: ${finding.severity} [${finding.ruleId}] ${finding.message}"
    }

    private class Report(
        val ruleCount: Int,
        val findings: List<Finding>,
        val ruleFailures: List<RuleFailure>,
        val suppressedCount: Int,
        val warnings: List<String>,
    ) {
        fun count(severity: Severity): Int = findings.count { it.severity == severity }
    }

    /**
     * Reads what `JsonReporter` wrote. Groovy's JSON parser comes with Gradle, so the plugin needs no JSON
     * library of its own.
     */
    private fun read(file: Path): Report {
        val json = JsonSlurper().parseText(Files.readString(file)) as Map<*, *>
        return Report(
            ruleCount = (json["rules"] as? List<*>).orEmpty().size,
            findings = json.objects("findings").map { finding ->
                Finding(
                    ruleId = finding.string("ruleId").orEmpty(),
                    severity = Severity.valueOf(finding.string("severity") ?: Severity.WARNING.name),
                    message = finding.string("message").orEmpty(),
                    location = finding.string("file")?.let { Location(it, finding.int("line"), finding.int("column")) },
                    target = finding.string("target"),
                )
            },
            ruleFailures = json.objects("ruleFailures").map {
                RuleFailure(it.string("ruleId").orEmpty(), it.string("message").orEmpty())
            },
            suppressedCount = (json["suppressed"] as? List<*>).orEmpty().size,
            warnings = json.objects("warnings").mapNotNull { it.string("message") },
        )
    }

    private fun Map<*, *>.objects(key: String): List<Map<*, *>> =
        (this[key] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()

    private fun Map<*, *>.string(key: String): String? = this[key] as? String

    private fun Map<*, *>.int(key: String): Int? = (this[key] as? Number)?.toInt()
}
