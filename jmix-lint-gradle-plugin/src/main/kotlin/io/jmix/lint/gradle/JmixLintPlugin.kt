package io.jmix.lint.gradle

import io.jmix.lint.core.Severity
import io.jmix.lint.core.report.JsonReporter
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

        project.plugins.withType(JavaPlugin::class.java) {
            registerLintTask(project, extension)
        }
    }

    private fun registerLintTask(project: Project, extension: JmixLintExtension) {
        val main = project.extensions.getByType(JavaPluginExtension::class.java)
            .sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME)
        val compileTaskNames = COMPILED_LANGUAGES.map { main.getCompileTaskName(it) }

        // No group: it stays out of the 'tasks' listing. Users run jmixLint.
        val analyzeTask = project.tasks.register(ANALYZE_TASK_NAME, JmixLintAnalyzeTask::class.java) {
            description = "Runs the Jmix Lint rules and writes the reports. Run $TASK_NAME to see the findings."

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
            modulePath.set(project.path)
            moduleDirectory.set(
                project.rootDir.toPath().relativize(project.projectDir.toPath()).toString()
                    .replace(File.separatorChar, '/')
            )
            reportsDir.set(extension.reportsDir)
        }

        val lintTask = project.tasks.register(TASK_NAME, JmixLintTask::class.java) {
            group = LifecycleBasePlugin.VERIFICATION_GROUP
            description = "Checks the project with Jmix Studio inspection rules."

            // The analysis task's output, so this task depends on it
            jsonReport.set(analyzeTask.flatMap { it.reportsDir.file(JsonReporter.FILE_NAME) })
            failOnSeverity.set(extension.failOnSeverity)
            ignoreFailures.set(extension.ignoreFailures)
        }

        project.tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME) {
            dependsOn(extension.runOnCheck.map { enabled -> if (enabled) listOf(lintTask) else emptyList() })
        }
    }

    companion object {
        const val EXTENSION_NAME = "jmixLint"
        const val TASK_NAME = "jmixLint"
        const val ANALYZE_TASK_NAME = "jmixLintAnalyze"

        private val COMPILED_LANGUAGES = listOf("java", "kotlin", "groovy")
        private val ENHANCE_TASK_NAMES = listOf("enhanceJmixMain")
    }
}
