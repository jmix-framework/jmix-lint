package io.jmix.lint.gradle

import io.jmix.lint.core.baseline.Baseline
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import java.nio.file.Files

/**
 * [JmixLintBaselineTask] for all modules of a build and of the builds it includes: writes each module's baseline
 * file, where its `jmixLint` and [JmixLintAllTask] read it, from the merged analysis ([JmixLintAnalyzeAllTask]).
 */
@UntrackedTask(because = "Writes the baselines every time it is asked to")
abstract class JmixLintBaselineAllTask : DefaultTask() {

    /** The result of [JmixLintAnalyzeAllTask]. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val analysisResult: RegularFileProperty

    @TaskAction
    fun write() {
        for (module in LintFiles.readAll(analysisResult.get().asFile.toPath())) {
            val file = module.baseline ?: continue
            file.parent?.let { Files.createDirectories(it) }
            Files.writeString(file, Baseline.render(module.result, module.moduleDir))
            logger.lifecycle("Jmix Lint baseline: ${module.result.findings.size} findings of ${module.result.module} written to $file")
        }
    }
}
