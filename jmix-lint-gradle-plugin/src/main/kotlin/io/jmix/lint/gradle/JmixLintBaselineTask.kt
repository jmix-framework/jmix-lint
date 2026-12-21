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

import io.jmix.lint.core.baseline.Baseline
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.api.tasks.options.Option
import java.nio.file.Files

/**
 * Writes the module's findings, suppressed ones aside, to its baseline file, which [JmixLintTask] then reports
 * apart: from then on, it reports and fails on the findings added since.
 */
@UntrackedTask(because = "Writes the baseline every time it is asked to")
abstract class JmixLintBaselineTask : DefaultTask() {

    /** The result of [JmixLintAnalyzeTask]. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val analysisResult: RegularFileProperty

    /**
     * Not an output: it is usually in the module's directory, which other tasks may read, and [JmixLintTask] reads
     * it without depending on this task.
     */
    @get:Internal
    abstract val baselineFile: RegularFileProperty

    /** The module's directory, with which the reports' paths start and the baseline's don't. */
    @get:Input
    abstract val moduleDirectory: Property<String>

    /** The module's project directory, against which [useBaseline] resolves its path. */
    @get:Internal
    abstract val projectDirectory: DirectoryProperty

    @Option(
        option = "baseline",
        description = "The baseline file to write, relative to the module's directory. For this run: overrides the " +
            "Gradle property jmixLint.baseline and baseline in jmixLint { }, default jmix-lint-baseline.json.",
    )
    fun useBaseline(path: String) {
        baselineFile.set(projectDirectory.file(path))
    }

    @TaskAction
    fun write() {
        val result = LintFiles.readResult(analysisResult.get().asFile.toPath())
        val file = baselineFile.get().asFile.toPath()
        file.parent?.let { Files.createDirectories(it) }
        Files.writeString(file, Baseline.render(result, moduleDirectory.get()))
        logger.lifecycle("Jmix Lint baseline: ${result.findings.size} findings written to ${JmixLintTask.link(file)}")
    }
}
