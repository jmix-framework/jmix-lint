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

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * `jmixLintAll` at the root of a multi-project build and of a composite. The composite's builds resolve the plugin
 * from the published test repository, as users do: TestKit's plugin classpath reaches the root build only.
 */
class JmixLintAllFunctionalTest {

    @TempDir
    lateinit var projectDir: File

    // A multi-project build

    @Test
    fun `checks all modules of a multi-project build in one report, and fails once`() {
        multiProject("\njmixLint {\n    failOnSeverity = io.jmix.lint.core.Severity.WARNING\n}\n")

        val result = runner(projectDir, "jmixLintAll").withPluginClasspath().buildAndFail()

        assertTrue(result.output.contains("core/src/main/resources/com/company/menu.xml:3:")) { result.output }
        assertTrue(result.output.contains("web/src/main/resources/com/company/menu.xml:3:")) { result.output }
        assertTrue(result.output.contains("Jmix Lint: 2 modules, ")) { result.output }
        assertTrue(
            result.output.contains(
                " 0 errors, 2 warnings, 0 infos. Report: " + projectDir.canonicalFile.resolve("build/reports/jmix-lint-all/jmix-lint.json").toPath().toUri() + "\n"
            )
        ) { result.output }
        assertTrue(result.output.contains("Jmix Lint found 2 problem(s) with severity WARNING or higher")) { result.output }
        assertEquals(listOf(":jmixLintAll"), result.tasks.filter { it.outcome == TaskOutcome.FAILED }.map { it.path })
        // -q hides the findings, but not the summary line with the report
        val quiet = runner(projectDir, "jmixLintAll", "-q").withPluginClasspath().buildAndFail()
        assertTrue(quiet.output.contains("Jmix Lint: 2 modules, ")) { quiet.output }
        assertFalse(quiet.output.contains("menu.xml:3:")) { quiet.output }
        // The modules' own tasks don't run
        assertNull(result.task(":core:jmixLint"))
        val json = projectDir.resolve("build/reports/jmix-lint-all/jmix-lint.json").readText()
        assertTrue(json.contains("\"modules\": [\n    {\n      \"module\": \":core\",\n      \"errors\": 0,\n      \"warnings\": 1,")) { json }
        assertTrue(json.contains("\"module\": \":web\",\n      \"ruleId\": \"JmixMenuItemIcon\"")) { json }
        val sarif = projectDir.resolve("build/reports/jmix-lint-all/jmix-lint.sarif").readText()
        // A run for each module
        assertEquals(2, Regex("\"driver\"").findAll(sarif).count()) { sarif }
        assertTrue(sarif.contains("\"module\": \":core\"") && sarif.contains("\"module\": \":web\"")) { sarif }
    }

    @Test
    fun `a module's failing jmixLint doesn't keep jmixLintAll from reporting`() {
        multiProject("")
        projectDir.resolve("core/build.gradle").appendText("\njmixLint {\n    failOnSeverity = io.jmix.lint.core.Severity.WARNING\n}\n")

        val result = runner(projectDir, "jmixLint", "jmixLintAll", "--continue").withPluginClasspath().buildAndFail()

        assertEquals(TaskOutcome.FAILED, result.task(":core:jmixLint")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, result.task(":jmixLintAll")?.outcome)
        assertTrue(result.output.contains("Jmix Lint: 2 modules, ")) { result.output }
    }

    @Test
    fun `jmixLintBaselineAll records each module's baseline, which jmixLintAll and the module's jmixLint apply`() {
        multiProject("")

        val baselines = runner(projectDir, "jmixLintBaselineAll").withPluginClasspath().build()

        assertTrue(
            baselines.output.contains(
                "Jmix Lint baseline: 1 findings of :core written to " +
                    projectDir.canonicalFile.resolve("core/jmix-lint-baseline.json").toPath().toUri()
            )
        ) { baselines.output }
        val file = projectDir.resolve("core/jmix-lint-baseline.json").readText()
        assertTrue(file.contains("\"file\": \"src/main/resources/com/company/menu.xml\"")) { file }
        val all = runner(projectDir, "jmixLintAll").withPluginClasspath().build()
        assertTrue(all.output.contains("0 errors, 0 warnings, 0 infos, 2 in baseline. Report: ")) { all.output }
        val module = runner(projectDir, ":core:jmixLint").withPluginClasspath().build()
        assertTrue(module.output.contains("0 errors, 0 warnings, 0 infos, 1 in baseline. Report: ")) { module.output }
    }

    @Test
    fun `an agent's baselines for all modules, which must exist once named`() {
        multiProject("")
        val property = "-PjmixLint.baseline=build/agent-baseline.json"

        val missing = runner(projectDir, "jmixLintAll", property).withPluginClasspath().buildAndFail()
        assertTrue(missing.output.contains("agent-baseline.json of :core not found. Create it with jmixLintBaselineAll")) { missing.output }

        // In one run: the baselines are written first
        val result = runner(projectDir, "jmixLintAll", "jmixLintBaselineAll", property).withPluginClasspath().build()

        assertTrue(projectDir.resolve("web/build/agent-baseline.json").isFile)
        assertTrue(result.output.contains("0 errors, 0 warnings, 0 infos, 2 in baseline. Report: ")) { result.output }
    }

    @Test
    fun `the options of jmixLintAll and jmixLintBaselineAll, with a baseline in each module`() {
        multiProject("")

        val missing = runner(projectDir, "jmixLintAll", "--baseline=build/agent-baseline.json").withPluginClasspath().buildAndFail()
        assertTrue(missing.output.contains("agent-baseline.json of :core not found. Create it with jmixLintBaselineAll")) { missing.output }

        runner(projectDir, "jmixLintBaselineAll", "--baseline=build/agent-baseline.json").withPluginClasspath().build()
        assertTrue(projectDir.resolve("core/build/agent-baseline.json").isFile)
        assertTrue(projectDir.resolve("web/build/agent-baseline.json").isFile)
        assertFalse(projectDir.resolve("core/jmix-lint-baseline.json").exists())

        val clean = runner(projectDir, "jmixLintAll", "--baseline=build/agent-baseline.json", "--fail-on-severity=WARNING")
            .withPluginClasspath().build()
        assertTrue(clean.output.contains("0 errors, 0 warnings, 0 infos, 2 in baseline. Report: ")) { clean.output }

        val failure = runner(projectDir, "jmixLintAll", "--fail-on-severity=WARNING", "--max-printed-findings=1")
            .withPluginClasspath().buildAndFail()
        assertEquals(1, Regex("""\[JmixMenuItemIcon]""").findAll(failure.output).count()) { failure.output }
        assertTrue(
            failure.output.contains(
                "About a rule: ./gradlew :jmixLintRules --rule <id>. Options of this task: ./gradlew help --task :jmixLintAll"
            )
        ) { failure.output }
        val help = runner(projectDir, "help", "--task", "jmixLintAll").withPluginClasspath().build().output
        assertTrue(help.contains("--baseline") && help.contains("--no-ignore-failures")) { help }
    }

    @Test
    fun `one maxPrintedFindings for all modules`() {
        multiProject("\njmixLint {\n    maxPrintedFindings = 1\n}\n")

        val result = runner(projectDir, "jmixLintAll").withPluginClasspath().build()

        assertEquals(1, Regex("""\[JmixMenuItemIcon]""").findAll(result.output).count()) { result.output }
        assertTrue(
            result.output.contains("Jmix Lint: 1 more findings not printed (maxPrintedFindings = 1): 1 warning.\n")
        ) { result.output }
    }

    @Test
    fun `jmixLintAll works with the configuration cache`() {
        multiProject("")

        runner(projectDir, "jmixLintAll", "--configuration-cache").withPluginClasspath().build()
        val second = runner(projectDir, "jmixLintAll", "--configuration-cache").withPluginClasspath().build()

        assertTrue(second.output.contains("Reusing configuration cache.")) { second.output }
        assertTrue(second.output.contains("Jmix Lint: 2 modules, ")) { second.output }
    }

    // A composite: the root includes `addon`, a build with the module `core`, and `app`, a build of one module

    @Test
    fun `checks the modules of all included builds, with paths and module names from the composite's root`() {
        composite()

        val result = runner(projectDir, "jmixLintAll").build()

        assertTrue(result.output.contains("addon/core/src/main/resources/com/company/menu.xml:3:")) { result.output }
        assertTrue(result.output.contains("app/src/main/resources/com/company/menu.xml:3:")) { result.output }
        assertTrue(result.output.contains("Jmix Lint: 2 modules, ")) { result.output }
        val json = projectDir.resolve("build/reports/jmix-lint-all/jmix-lint.json").readText()
        assertTrue(json.contains("\"module\": \":addon:core\"")) { json }
        assertTrue(json.contains("\"module\": \":app\"")) { json }
        // A module's own task, run from the composite, has the same paths
        val module = runner(projectDir, ":app:jmixLint").build()
        assertTrue(module.output.contains("app/src/main/resources/com/company/menu.xml:3:")) { module.output }
    }

    @Test
    fun `the baseline option of the composite's root names a file in each module of the included builds`() {
        composite()

        runner(projectDir, "jmixLintBaselineAll", "--baseline=build/agent-baseline.json").build()

        assertTrue(projectDir.resolve("addon/core/build/agent-baseline.json").isFile)
        assertTrue(projectDir.resolve("app/build/agent-baseline.json").isFile)
        val result = runner(projectDir, "jmixLintAll", "--baseline=build/agent-baseline.json").build()
        assertTrue(result.output.contains("0 warnings, 0 infos, 2 in baseline")) { result.output }
    }

    @Test
    fun `baselines recorded at the composite's root match in the included builds alone`() {
        composite()

        runner(projectDir, "jmixLintBaselineAll").build()

        val file = projectDir.resolve("addon/core/jmix-lint-baseline.json").readText()
        assertTrue(file.contains("\"file\": \"src/main/resources/com/company/menu.xml\"")) { file }
        val addon = runner(projectDir.resolve("addon"), "jmixLintAll").build()
        assertTrue(addon.output.contains("Jmix Lint: 1 module, ")) { addon.output }
        assertTrue(addon.output.contains("0 warnings, 0 infos, 1 in baseline")) { addon.output }
        val app = runner(projectDir.resolve("app"), "jmixLint").build()
        assertTrue(app.output.contains("0 warnings, 0 infos, 1 in baseline")) { app.output }
    }

    @Test
    fun `includedBuilds chooses the included builds to check`() {
        composite()
        projectDir.resolve("build.gradle").appendText("\njmixLint {\n    includedBuilds = ['app']\n}\n")

        val result = runner(projectDir, "jmixLintAll").build()

        assertTrue(result.output.contains("Jmix Lint: 1 module, ")) { result.output }
        assertTrue(result.output.contains("app/src/main/resources/com/company/menu.xml:3:")) { result.output }
        assertFalse(result.output.contains("addon/core/")) { result.output }
    }

    @Test
    fun `an included build without the plugin fails with Gradle's message`() {
        composite()
        projectDir.resolve("app/build.gradle").writeText("plugins {\n    id 'java'\n}\n")

        val result = runner(projectDir, "jmixLintAll").buildAndFail()

        assertTrue(result.output.contains("Task with name 'jmixLintAnalyzeBuild' not found in project ':app'")) { result.output }
    }

    @Test
    fun `jmixLintAll in a composite works with the configuration cache`() {
        composite()

        runner(projectDir, "jmixLintAll", "--configuration-cache").build()
        val second = runner(projectDir, "jmixLintAll", "--configuration-cache").build()

        assertTrue(second.output.contains("Reusing configuration cache.")) { second.output }
        assertTrue(second.output.contains("addon/core/src/main/resources/com/company/menu.xml:3:")) { second.output }
    }

    /** A root without Java code, configured by [rootConfig], and the modules `core` and `web`. */
    private fun multiProject(rootConfig: String) {
        projectDir.resolve("settings.gradle").writeText("rootProject.name = 'sample'\ninclude 'core', 'web'\n")
        projectDir.resolve("build.gradle").writeText("plugins {\n    id 'io.jmix.lint'\n}\n$rootConfig")
        for (name in listOf("core", "web")) {
            projectDir.resolve("$name/build.gradle").apply {
                parentFile.mkdirs()
                writeText("plugins {\n    id 'java'\n    id 'io.jmix.lint'\n}\n")
            }
            writeMenuWithWarning(projectDir.resolve(name))
        }
    }

    private fun composite() {
        val repo = System.getProperty("jmixLint.testRepo").replace('\\', '/')
        val version = System.getProperty("jmixLint.version")
        fun settings(dir: File, name: String, extra: String) = dir.resolve("settings.gradle").apply {
            parentFile.mkdirs()
            writeText(
                "pluginManagement {\n    repositories {\n        maven { url = uri('$repo') }\n    }\n}\n" +
                    "rootProject.name = '$name'\n$extra\n"
            )
        }
        settings(projectDir, "composite", "includeBuild 'addon'\nincludeBuild 'app'")
        projectDir.resolve("build.gradle").writeText("plugins {\n    id 'io.jmix.lint' version '$version'\n}\n")

        val addon = projectDir.resolve("addon")
        settings(addon, "addon-root", "include 'core'")
        addon.resolve("build.gradle").writeText("plugins {\n    id 'io.jmix.lint' version '$version'\n}\n")
        addon.resolve("core/build.gradle").apply {
            parentFile.mkdirs()
            writeText("plugins {\n    id 'java'\n    id 'io.jmix.lint'\n}\n")
        }
        writeMenuWithWarning(addon.resolve("core"))

        val app = projectDir.resolve("app")
        settings(app, "app", "")
        app.resolve("build.gradle").writeText("plugins {\n    id 'java'\n    id 'io.jmix.lint' version '$version'\n}\n")
        writeMenuWithWarning(app)
    }

    /** A menu item with an empty icon: a warning that needs no library. */
    private fun writeMenuWithWarning(moduleDir: File) {
        moduleDir.resolve("src/main/resources/com/company/menu.xml").apply {
            parentFile.mkdirs()
            writeText("<menu-config xmlns=\"http://jmix.io/schema/flowui/menu\">\n    <item id=\"customers\">\n        <icon><svgIcon icon=\"\"/></icon>\n    </item>\n</menu-config>\n")
        }
    }

    private fun runner(dir: File, vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(dir)
        .withArguments(*arguments, "--stacktrace")
        .forwardOutput()
}
