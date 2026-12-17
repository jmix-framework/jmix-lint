package io.jmix.lint.gradle

import io.jmix.lint.core.baseline.Baseline
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.api.tasks.options.Option
import java.nio.file.Files
import java.nio.file.Path

/**
 * [JmixLintBaselineTask] for all modules of a build and of the builds it includes: writes each module's baseline
 * file, where its `jmixLint` and [JmixLintAllTask] read it, from the merged analysis ([JmixLintAnalyzeBuildTask]).
 */
@UntrackedTask(because = "Writes the baselines every time it is asked to")
abstract class JmixLintBaselineAllTask : DefaultTask() {

    /** The result of [JmixLintAnalyzeBuildTask]. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val analysisResult: RegularFileProperty

    /** The baseline file of every module, relative to its directory, in place of the one each module sets. */
    @get:Option(
        option = "baseline",
        description = "The baseline file to write in each module, relative to the module's directory. For this run: " +
            "overrides the Gradle property jmixLint.baseline and baseline in jmixLint { } of every module, default " +
            "jmix-lint-baseline.json.",
    )
    @get:Input
    @get:Optional
    abstract val baselinePath: Property<String>

    /** The root directory of the outermost build, to which the modules' directories are relative. */
    @get:Internal
    abstract val treeRootDirectory: Property<String>

    @TaskAction
    fun write() {
        for (module in LintFiles.readAll(analysisResult.get().asFile.toPath())) {
            val file = baselinePath.orNull?.let { Path.of(treeRootDirectory.get(), module.moduleDir).resolve(it) }
                ?: module.baseline
                ?: continue
            file.parent?.let { Files.createDirectories(it) }
            Files.writeString(file, Baseline.render(module.result, module.moduleDir))
            logger.lifecycle("Jmix Lint baseline: ${module.result.findings.size} findings of ${module.result.module} written to $file")
        }
    }
}
