package io.jmix.lint.gradle

import io.jmix.lint.core.BuiltInRules
import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.LintEngine
import io.jmix.lint.core.LintResult
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.report.JsonReporter
import io.jmix.lint.core.report.SarifReporter
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.nio.file.Files
import java.nio.file.Path

/**
 * Runs the Jmix Lint rules and writes JSON and SARIF reports.
 *
 * Must stay configuration-cache compatible: no `Project` access in the task action, and every file
 * or setting it reads is declared as an input.
 */
@CacheableTask
abstract class JmixLintTask : DefaultTask() {

    /** The project's classes as compiled, before entity enhancement. */
    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val classesDirs: ConfigurableFileCollection

    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDirs: ConfigurableFileCollection

    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val resourceDirs: ConfigurableFileCollection

    @get:Classpath
    abstract val compileClasspath: ConfigurableFileCollection

    @get:Input
    abstract val disabledRules: SetProperty<String>

    @get:Input
    abstract val failOnSeverity: Property<Severity>

    @get:Input
    abstract val ignoreFailures: Property<Boolean>

    /** Only used to make reported paths relative, so it doesn't affect the cache key. */
    @get:Internal
    abstract val projectDirectory: DirectoryProperty

    /** Gradle path of the module, e.g. `:core`. Written to the reports. */
    @get:Input
    abstract val modulePath: Property<String>

    /** The module's directory relative to the root project. Reported file paths start with it. */
    @get:Input
    abstract val moduleDirectory: Property<String>

    @get:OutputDirectory
    abstract val reportsDir: DirectoryProperty

    @TaskAction
    fun lint() {
        val context = LintContext(
            projectDir = projectDirectory.get().asFile.toPath(),
            classesDirs = classesDirs.existingPaths(),
            sourceDirs = sourceDirs.existingPaths(),
            resourceDirs = resourceDirs.existingPaths(),
            classpath = compileClasspath.existingPaths(),
            module = modulePath.get(),
            moduleDir = moduleDirectory.get(),
        )
        logger.info(
            "Jmix Lint: ${context.classes.names.size} project classes, using Javassist ${ProjectClasses.libraryVersion}"
        )
        val result = LintEngine(BuiltInRules.all).run(context, disabledRules.get())

        val reportsPath = reportsDir.get().asFile.toPath()
        Files.createDirectories(reportsPath)
        val jsonReport = reportsPath.resolve(JsonReporter.FILE_NAME)
        Files.writeString(jsonReport, JsonReporter.render(result))
        Files.writeString(reportsPath.resolve(SarifReporter.FILE_NAME), SarifReporter.render(result))

        logResult(result, jsonReport)

        val threshold = failOnSeverity.get()
        val failing = result.findingsAtLeast(threshold)
        if (failing.isNotEmpty() && !ignoreFailures.get()) {
            throw GradleException(
                "Jmix Lint found ${failing.size} problem(s) with severity $threshold or higher. See $jsonReport"
            )
        }
    }

    private fun logResult(result: LintResult, jsonReport: Path) {
        result.findings.forEach { logger.lifecycle(format(it)) }
        result.ruleFailures.forEach { logger.warn("Jmix Lint rule ${it.ruleId} failed: ${it.message}") }
        logger.lifecycle(
            "Jmix Lint: ${result.rules.size} rules, ${result.count(Severity.ERROR)} errors, " +
                "${result.count(Severity.WARNING)} warnings, ${result.count(Severity.INFO)} infos. " +
                "Report: $jsonReport"
        )
    }

    private fun format(finding: Finding): String {
        val where = finding.location
            ?.let { listOfNotNull(it.file, it.line, it.column).joinToString(":") }
            ?: finding.target
            ?: "<project>"
        return "$where: ${finding.severity} [${finding.ruleId}] ${finding.message}"
    }

    private fun ConfigurableFileCollection.existingPaths(): List<Path> =
        files.filter { it.exists() }.map { it.toPath() }
}
