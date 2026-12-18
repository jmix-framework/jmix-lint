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

import groovy.json.JsonOutput
import io.jmix.lint.core.JmixLint
import io.jmix.lint.gradle.LintFiles.objects
import io.jmix.lint.gradle.LintFiles.string
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import java.nio.file.Files
import java.nio.file.Path

/**
 * Merges the analysis results of a build's modules, and those of the builds it includes, with what applying each
 * module's baseline needs: its directory and its baseline file. [JmixLintAllTask] and [JmixLintBaselineAllTask] read
 * it. Registered on the root project of every build that applies the plugin, so that a composite finds it in each
 * included build, `:jmixLintAnalyzeBuild`, whether that build has one module or several.
 *
 * It only copies files, so it isn't cached. The properties are internal: the task depends on the analyses it reads
 * explicitly, and some of them are outputs of other builds.
 */
@UntrackedTask(because = "Merges the results of other tasks, those of included builds too, every time")
abstract class JmixLintAnalyzeBuildTask : DefaultTask() {

    /** The build-tree paths of the build's modules that apply the plugin, in the order of their projects. */
    @get:Internal
    abstract val modules: ListProperty<String>

    /** The result file of each module's [JmixLintAnalyzeTask], by module. */
    @get:Internal
    abstract val analysisFiles: MapProperty<String, String>

    /** Each module's directory relative to the outermost build's root, by module. */
    @get:Internal
    abstract val moduleDirectories: MapProperty<String, String>

    /** Each module's baseline file as [JmixLintTask] uses it, by module. */
    @get:Internal
    abstract val baselineFiles: MapProperty<String, String>

    /** Whether each module's baseline must exist, by module. */
    @get:Internal
    abstract val baselineRequired: MapProperty<String, Boolean>

    /** The files of this task in the included builds, merged as they are. */
    @get:Internal
    abstract val includedResults: ListProperty<String>

    @get:OutputFile
    abstract val resultFile: RegularFileProperty

    @TaskAction
    fun merge() {
        val entries = mutableListOf<Any?>()
        for (module in modules.get()) {
            val analysis = LintFiles.parse(Path.of(analysisFiles.get().getValue(module)))
            checkVersion((analysis["tool"] as? Map<*, *>)?.string("version"), "module $module")
            entries.add(linkedMapOf(
                "module" to module,
                "moduleDir" to moduleDirectories.get()[module].orEmpty(),
                "baseline" to baselineFiles.get()[module],
                "baselineRequired" to (baselineRequired.get()[module] ?: false),
                "analysis" to analysis,
            ))
        }
        for (included in includedResults.get()) {
            val file = Path.of(included)
            val json = LintFiles.parse(file)
            checkVersion(json.string("toolVersion"), "the included build of $file")
            entries.addAll(json.objects("modules"))
        }
        val output = resultFile.get().asFile.toPath()
        output.parent?.let { Files.createDirectories(it) }
        val all = linkedMapOf("format" to FORMAT, "toolVersion" to JmixLint.version, "modules" to entries)
        Files.writeString(output, JsonOutput.toJson(all))
    }

    /** One version in the whole composite: the format of the results is that of the version that wrote them. */
    private fun checkVersion(version: String?, what: String) {
        if (version != JmixLint.version) {
            throw GradleException(
                "Jmix Lint $version analyzed $what, but this build has Jmix Lint ${JmixLint.version}. " +
                    "Apply the same version of io.jmix.lint in every build of the composite."
            )
        }
    }

    companion object {
        /** Where the task writes, relative to the root project's directory, so that a composite knows where to read. */
        const val RESULT_PATH = "build/jmix-lint/analysis-all.json"

        private const val FORMAT = 1
    }
}
