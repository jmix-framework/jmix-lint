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
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.attributes.LibraryElements
import org.gradle.api.attributes.Usage
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.SourceSet
import org.gradle.language.base.plugins.LifecycleBasePlugin
import java.io.File

class JmixLintPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        val extension = project.extensions.create(EXTENSION_NAME, JmixLintExtension::class.java)
        extension.failOnSeverity.convention(Severity.ERROR)
        extension.ignoreFailures.convention(false)
        extension.maxPrintedFindings.convention(ConsoleReporter.DEFAULT_MAX_FINDINGS)
        extension.disabledRules.convention(emptySet())
        extension.reportsDir.convention(project.layout.buildDirectory.dir("reports/jmix-lint"))
        extension.runOnCheck.convention(false)
        // Data store names are the same in every module of an application, so subprojects take the root
        // project's limits unless they set their own.
        val rootExtension = project.rootProject.takeIf { it != project }?.extensions?.findByType(JmixLintExtension::class.java)
        if (rootExtension != null) {
            extension.dbNameLengths.convention(rootExtension.dbNameLengths)
        } else {
            extension.dbNameLengths.convention(emptyMap())
        }

        // In every project, so that a failure can name the one of its own project
        project.tasks.register(RULES_TASK_NAME, JmixLintRulesTask::class.java) {
            group = LifecycleBasePlugin.VERIFICATION_GROUP
            description = "Lists the Jmix Lint rules; with --rule <id>, describes one."
            disabledRules.set(extension.disabledRules)
            taskPath.set(taskPath(project, RULES_TASK_NAME))
        }

        project.plugins.withType(JavaPlugin::class.java) {
            registerLintTask(project, extension)
        }
        if (project == project.rootProject) {
            registerBuildTasks(project, extension)
        }
    }

    private fun registerLintTask(project: Project, extension: JmixLintExtension) {
        val main = project.extensions.getByType(JavaPluginExtension::class.java)
            .sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME)
        val compileTaskNames = COMPILED_LANGUAGES.map { main.getCompileTaskName(it) }
        val moduleDir = project.layout.projectDirectory
        // The Gradle property first, then the extension; both must name an existing file, the default needn't
        val configuredBaseline = project.providers.gradleProperty(BASELINE_PROPERTY)
            .map { moduleDir.file(it) }
            .orElse(extension.baseline)
        val effectiveBaseline = configuredBaseline.orElse(moduleDir.file(Baseline.FILE_NAME))

        // No group: it stays out of the 'tasks' listing. Users run jmixLint.
        val analyzeTask = project.tasks.register(ANALYZE_TASK_NAME, JmixLintAnalyzeTask::class.java) {
            description = "Runs the Jmix Lint rules. Run $TASK_NAME to see the findings."

            // The io.jmix plugin compiles Java, Kotlin and Groovy into this directory. Since Jmix 3.0 it
            // points sourceSets.main.output.classesDirs to an enhanced copy, so depending on the compile
            // tasks only (not on 'classes') keeps entity enhancement out of the lint run.
            classesDirs.from(main.java.classesDirectory)
            // Looked up when the task graph is built, not now: this block can run before a plugin applied
            // later (Kotlin, io.jmix) has registered its tasks.
            dependsOn(project.provider { compileTaskNames.filter { it in project.tasks.names } })
            // Jmix 2.x plugins enhance entities in place in the same directory; when enhancement runs in
            // the same build, read its result rather than racing it.
            mustRunAfter(project.provider { ENHANCE_TASK_NAMES.filter { it in project.tasks.names } })

            sourceDirs.from(main.allJava.sourceDirectories)
            // Hand-written resources only. Generated ones under the build directory (Vaadin adds
            // build/vaadin-generated) are written by tasks that only processResources depends on;
            // reading them here would make Gradle fail the build when both run.
            val buildDirectory = project.layout.buildDirectory
            resourceDirs.from(project.provider {
                val generated = buildDirectory.get().asFile.toPath()
                main.resources.srcDirs.filterNot { it.toPath().startsWith(generated) }
            })
            compileClasspath.from(main.compileClasspath)
            // The entries of the compile classpath that are other modules of this build: some rules compare
            // the module with the project's own modules only, as Studio does.
            val compileClasspathConfiguration = project.configurations.named(main.compileClasspathConfigurationName)
            projectClasspath.from(
                compileClasspathConfiguration.map { configuration ->
                    configuration.incoming.artifactView { componentFilter { it is ProjectComponentIdentifier } }.files
                }
            )
            projectClasspathModules.set(
                compileClasspathConfiguration.flatMap { configuration ->
                    configuration.incoming.artifactView { componentFilter { it is ProjectComponentIdentifier } }
                        .artifacts.resolvedArtifacts.map { artifacts ->
                            artifacts.associate { it.file.absolutePath to it.id.componentIdentifier.displayName }
                        }
                }
            )
            // The resources of those modules, which the compile classpath doesn't have: their menus, for example.
            // Gradle selects their runtime resources variant for the same components.
            val objects = project.objects
            projectResources.from(
                compileClasspathConfiguration.map { configuration ->
                    configuration.incoming.artifactView {
                        withVariantReselection()
                        lenient(true)
                        componentFilter { it is ProjectComponentIdentifier }
                        attributes {
                            attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage::class.java, Usage.JAVA_RUNTIME))
                            attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements::class.java, LibraryElements.RESOURCES))
                        }
                    }.files
                }
            )
            disabledRules.set(extension.disabledRules)
            dbNameLengths.set(extension.dbNameLengths)
            projectDirectory.set(project.layout.projectDirectory)
            // In a composite, the module's path and directory from the build that includes the others, which the
            // reports' readers run; the same as in its own build otherwise
            modulePath.set(project.buildTreePath)
            moduleDirectory.set(moduleDirectory(project))
            resultFile.set(project.layout.buildDirectory.file("jmix-lint/analysis.json"))
        }

        val baselineTask = project.tasks.register(BASELINE_TASK_NAME, JmixLintBaselineTask::class.java) {
            group = LifecycleBasePlugin.VERIFICATION_GROUP
            description = "Records the current Jmix Lint findings as the baseline: $TASK_NAME then reports the new ones."

            // The analysis task's output, so this task depends on it
            analysisResult.set(analyzeTask.flatMap { it.resultFile })
            baselineFile.set(effectiveBaseline)
            moduleDirectory.set(analyzeTask.flatMap { it.moduleDirectory })
            projectDirectory.set(moduleDir)
        }

        val lintTask = project.tasks.register(TASK_NAME, JmixLintTask::class.java) {
            group = LifecycleBasePlugin.VERIFICATION_GROUP
            description = "Checks the project with Jmix Studio inspection rules."

            // The analysis task's output, so this task depends on it
            analysisResult.set(analyzeTask.flatMap { it.resultFile })
            baselineFile.set(effectiveBaseline)
            baselineRequired.set(configuredBaseline.map { true }.orElse(false))
            moduleDirectory.set(analyzeTask.flatMap { it.moduleDirectory })
            projectDirectory.set(moduleDir)
            taskPath.set(taskPath(project, TASK_NAME))
            rulesTaskPath.set(taskPath(project, RULES_TASK_NAME))
            treeRootDirectory.set(treeRoot(project).absolutePath)
            // 'jmixLintBaseline jmixLint' reports against the new baseline
            mustRunAfter(baselineTask)
            failOnSeverity.set(failOnSeverity(project, extension))
            ignoreFailures.set(ignoreFailures(project, extension))
            maxPrintedFindings.set(maxPrintedFindings(project, extension))
            reportsDir.set(extension.reportsDir)
        }

        project.tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME) {
            dependsOn(extension.runOnCheck.map { enabled -> if (enabled) listOf(lintTask) else emptyList() })
        }
    }

    // A Gradle property takes precedence, so that a run can be stricter without changing the build

    private fun failOnSeverity(project: Project, extension: JmixLintExtension) =
        project.providers.gradleProperty(FAIL_ON_SEVERITY_PROPERTY).map(::parseSeverity).orElse(extension.failOnSeverity)

    private fun ignoreFailures(project: Project, extension: JmixLintExtension) =
        project.providers.gradleProperty(IGNORE_FAILURES_PROPERTY).map(::parseBoolean).orElse(extension.ignoreFailures)

    private fun maxPrintedFindings(project: Project, extension: JmixLintExtension) =
        project.providers.gradleProperty(MAX_PRINTED_FINDINGS_PROPERTY)
            .map { parseCount(it, "the Gradle property $MAX_PRINTED_FINDINGS_PROPERTY") }
            .orElse(extension.maxPrintedFindings)

    /**
     * The tasks of a build's root project. [ANALYZE_BUILD_TASK_NAME] on every root, hidden, so that a composite finds it
     * in each included build, whatever its layout. [ALL_TASK_NAME] and [BASELINE_ALL_TASK_NAME] only on a root that
     * aggregates: with subprojects, or with included builds. The modules are looked up when the task graph is built:
     * the root is configured before its subprojects apply the plugin.
     */
    private fun registerBuildTasks(project: Project, extension: JmixLintExtension) {
        val gradle = project.gradle
        extension.includedBuilds.convention(project.provider { gradle.includedBuilds.map { it.name } })
        val modules = project.provider {
            project.allprojects.filter { it.plugins.hasPlugin(JmixLintPlugin::class.java) && ANALYZE_TASK_NAME in it.tasks.names }
        }
        fun analyzeTask(module: Project) = module.tasks.named(ANALYZE_TASK_NAME, JmixLintAnalyzeTask::class.java).get()
        fun lintTask(module: Project) = module.tasks.named(TASK_NAME, JmixLintTask::class.java).get()

        val analyzeBuildTask = project.tasks.register(ANALYZE_BUILD_TASK_NAME, JmixLintAnalyzeBuildTask::class.java) {
            description = "Merges the Jmix Lint results of the build's modules and of the builds it includes."
            dependsOn(modules.map { all -> all.map { it.tasks.named(ANALYZE_TASK_NAME) } })
            dependsOn(extension.includedBuilds.map { names -> names.map { gradle.includedBuild(it).task(":$ANALYZE_BUILD_TASK_NAME") } })
            this.modules.set(modules.map { all -> all.map { it.buildTreePath } })
            analysisFiles.putAll(modules.map { all -> all.associate { it.buildTreePath to analyzeTask(it).resultFile.get().asFile.absolutePath } })
            moduleDirectories.putAll(modules.map { all -> all.associate { it.buildTreePath to analyzeTask(it).moduleDirectory.get() } })
            baselineFiles.putAll(modules.map { all ->
                all.mapNotNull { module -> lintTask(module).baselineFile.orNull?.let { module.buildTreePath to it.asFile.absolutePath } }.toMap()
            })
            baselineRequired.putAll(modules.map { all -> all.associate { it.buildTreePath to lintTask(it).baselineRequired.get() } })
            includedResults.set(extension.includedBuilds.map { names ->
                names.map { File(gradle.includedBuild(it).projectDir, JmixLintAnalyzeBuildTask.RESULT_PATH).absolutePath }
            })
            resultFile.set(project.layout.projectDirectory.file(JmixLintAnalyzeBuildTask.RESULT_PATH))
        }

        if (project.subprojects.isEmpty() && gradle.includedBuilds.isEmpty()) return

        val baselineAllTask = project.tasks.register(BASELINE_ALL_TASK_NAME, JmixLintBaselineAllTask::class.java) {
            group = LifecycleBasePlugin.VERIFICATION_GROUP
            description = "Records the current Jmix Lint findings of all modules as their baselines, those of included builds too."
            analysisResult.set(analyzeBuildTask.flatMap { it.resultFile })
            treeRootDirectory.set(treeRoot(project).absolutePath)
        }
        project.tasks.register(ALL_TASK_NAME, JmixLintAllTask::class.java) {
            group = LifecycleBasePlugin.VERIFICATION_GROUP
            description = "Checks all modules, those of included builds too, with Jmix Studio inspection rules, in one report."
            analysisResult.set(analyzeBuildTask.flatMap { it.resultFile })
            modulePath.set(project.buildTreePath)
            treeRootDirectory.set(treeRoot(project).absolutePath)
            taskPath.set(taskPath(project, ALL_TASK_NAME))
            rulesTaskPath.set(taskPath(project, RULES_TASK_NAME))
            // 'jmixLintBaselineAll jmixLintAll', or a module's jmixLintBaseline, reports against the new baselines
            mustRunAfter(baselineAllTask)
            mustRunAfter(modules.map { all -> all.map { it.tasks.named(BASELINE_TASK_NAME) } })
            failOnSeverity.set(failOnSeverity(project, extension))
            ignoreFailures.set(ignoreFailures(project, extension))
            maxPrintedFindings.set(maxPrintedFindings(project, extension))
            reportsDir.set(project.layout.buildDirectory.dir(ALL_REPORTS_DIR))
        }
    }

    /**
     * The project's directory relative to the root project of the outermost build: of a composite, the build that
     * includes the others. A module of an included build is then `addon/core`, not `core`, as seen from where the
     * composite is run. Reading the outermost build is the cross-build access that Gradle's isolated projects will
     * forbid; it is only needed in a composite.
     */
    private fun moduleDirectory(project: Project): String =
        treeRoot(project).toPath().toAbsolutePath().normalize()
            .relativize(project.projectDir.toPath().toAbsolutePath().normalize())
            .toString().replace(File.separatorChar, '/')

    /** The root directory of the outermost build, to which [moduleDirectory] is relative. */
    private fun treeRoot(project: Project): File {
        var gradle = project.gradle
        while (true) gradle = gradle.parent ?: break
        return if (gradle === project.gradle) project.rootDir else gradle.rootProject.projectDir
    }

    /** The path of the project's task [name] as it is run from the outermost build, `:addon:jmixLint` in a composite. */
    private fun taskPath(project: Project, name: String): String =
        if (project.buildTreePath == ":") ":$name" else "${project.buildTreePath}:$name"

    companion object {
        const val EXTENSION_NAME = "jmixLint"
        const val TASK_NAME = "jmixLint"
        const val ANALYZE_TASK_NAME = "jmixLintAnalyze"
        const val BASELINE_TASK_NAME = "jmixLintBaseline"
        /**
         * Not `...All`: Gradle takes a task name that isn't found for an abbreviation, and `jmixLintAll` would run
         * `jmixLintAnalyzeAll` in a single-module build, where there is no `jmixLintAll`, and pass without a word.
         */
        const val ANALYZE_BUILD_TASK_NAME = "jmixLintAnalyzeBuild"
        const val ALL_TASK_NAME = "jmixLintAll"
        const val BASELINE_ALL_TASK_NAME = "jmixLintBaselineAll"
        const val RULES_TASK_NAME = "jmixLintRules"

        /** Beside the modules' reports dir, `reports/jmix-lint`: a single-module root writes there too. */
        const val ALL_REPORTS_DIR = "reports/jmix-lint-all"
        const val BASELINE_PROPERTY = "jmixLint.baseline"
        const val FAIL_ON_SEVERITY_PROPERTY = "jmixLint.failOnSeverity"
        const val IGNORE_FAILURES_PROPERTY = "jmixLint.ignoreFailures"
        const val MAX_PRINTED_FINDINGS_PROPERTY = "jmixLint.maxPrintedFindings"

        private val COMPILED_LANGUAGES = listOf("java", "kotlin", "groovy")
        private val ENHANCE_TASK_NAMES = listOf("enhanceJmixMain")

        /** A severity name in any case, as in `-PjmixLint.failOnSeverity=warning`. */
        private fun parseSeverity(value: String): Severity =
            Severity.values().firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
                ?: throw GradleException(
                    "Invalid value '$value' of the Gradle property $FAIL_ON_SEVERITY_PROPERTY: use " +
                        Severity.values().joinToString(", ") { it.name }
                )

        /** `true` or `false` in any case; anything else is a mistake, not `false`. */
        private fun parseBoolean(value: String): Boolean = when (value.trim().lowercase()) {
            "true" -> true
            "false" -> false
            else -> throw GradleException(
                "Invalid value '$value' of the Gradle property $IGNORE_FAILURES_PROPERTY: use true or false"
            )
        }

        /** A number of findings, 0 or more, given by [source]: a Gradle property or an option. */
        internal fun parseCount(value: String, source: String): Int = value.trim().toIntOrNull()?.takeIf { it >= 0 }
            ?: throw GradleException("Invalid value '$value' of $source: use a number, 0 for all")
    }
}
