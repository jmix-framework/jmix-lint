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

import io.jmix.lint.core.BuiltInRules
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.LintEngine
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.report.JsonReporter
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.nio.file.Files
import java.nio.file.Path

/**
 * Runs the Jmix Lint rules and writes their result, in the format of the JSON report, to [resultFile]. It neither
 * prints the findings nor fails on them: [JmixLintTask] applies the baseline, writes the reports, prints and fails
 * on every run, also when this task is up to date or comes from the build cache.
 *
 * Must stay configuration-cache compatible: no `Project` access in the task action, and every file
 * or setting it reads is declared as an input.
 */
@CacheableTask
abstract class JmixLintAnalyzeTask : DefaultTask() {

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

    /** The entries of [compileClasspath] that are other modules of the build. */
    @get:Classpath
    abstract val projectClasspath: ConfigurableFileCollection

    /**
     * The module each entry of [projectClasspath] belongs to, by absolute path: a module with Java and Kotlin has
     * a class directory for each. Derived from the entries, so not part of the cache key.
     */
    @get:Internal
    abstract val projectClasspathModules: MapProperty<String, String>

    /** The resource directories of the modules in [projectClasspath], which the compile classpath doesn't have. */
    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val projectResources: ConfigurableFileCollection

    @get:Input
    abstract val disabledRules: SetProperty<String>

    /** The longest table, index and column name per data store. */
    @get:Input
    abstract val dbNameLengths: MapProperty<String, Int>

    /** Only used to make reported paths relative, so it doesn't affect the cache key. */
    @get:Internal
    abstract val projectDirectory: DirectoryProperty

    /** Gradle path of the module, e.g. `:core`. Written to the reports. */
    @get:Input
    abstract val modulePath: Property<String>

    /** The module's directory relative to the root project. Reported file paths start with it. */
    @get:Input
    abstract val moduleDirectory: Property<String>

    @get:OutputFile
    abstract val resultFile: RegularFileProperty

    @TaskAction
    fun analyze() {
        val context = LintContext(
            projectDir = projectDirectory.get().asFile.toPath(),
            classesDirs = classesDirs.existingPaths(),
            sourceDirs = sourceDirs.existingPaths(),
            resourceDirs = resourceDirs.existingPaths(),
            classpath = compileClasspath.existingPaths(),
            projectClasspath = projectClasspath.existingPaths(),
            projectClasspathModules = projectClasspathModules.get().mapKeys { Path.of(it.key) },
            projectResources = projectResources.existingPaths(),
            module = modulePath.get(),
            moduleDir = moduleDirectory.get(),
            dbNameLengths = dbNameLengths.get(),
        )
        logger.info(
            "Jmix Lint: ${context.classes.names.size} project classes, using Javassist ${ProjectClasses.libraryVersion}"
        )
        val start = System.nanoTime()
        val result = LintEngine(BuiltInRules.all).run(context, disabledRules.get())
        logger.info("Jmix Lint: rules ran in ${(System.nanoTime() - start) / 1_000_000} ms")
        context.classpathIndex.summary?.let { logger.info("Jmix Lint: classpath index of $it") }

        val file = resultFile.get().asFile.toPath()
        file.parent?.let { Files.createDirectories(it) }
        Files.writeString(file, JsonReporter.render(result))
    }

    private fun ConfigurableFileCollection.existingPaths(): List<Path> =
        files.filter { it.exists() }.map { it.toPath() }
}
