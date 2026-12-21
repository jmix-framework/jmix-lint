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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class JmixLintBaselineFunctionalTest {

    @TempDir
    lateinit var projectDir: File

    @BeforeEach
    fun createProject() {
        projectDir.resolve("settings.gradle").writeText("rootProject.name = 'sample'\n")
        projectDir.resolve("build.gradle").writeText(
            """
            plugins {
                id 'java'
                id 'io.jmix.lint'
            }

            jmixLint {
                failOnSeverity = io.jmix.lint.core.Severity.WARNING
            }
            """.trimIndent()
        )
        writeMenuWithWarning("menu.xml")
    }

    @Test
    fun `reports and fails only on findings the baseline doesn't record`() {
        val baseline = runner("jmixLintBaseline").build()

        // A file:// URL, which IDE consoles link
        assertTrue(
            baseline.output.contains(
                "Jmix Lint baseline: 1 findings written to " + projectDir.canonicalFile.resolve("jmix-lint-baseline.json").toPath().toUri()
            )
        ) { baseline.output }
        val file = projectDir.resolve("jmix-lint-baseline.json").readText()
        assertTrue(file.contains("\"ruleId\": \"JmixMenuItemIcon\""))
        assertTrue(file.contains("\"file\": \"src/main/resources/com/company/menu.xml\""))

        val clean = runner("jmixLint").build()

        // The baseline isn't an input of the analysis
        assertEquals(TaskOutcome.UP_TO_DATE, clean.task(":jmixLintAnalyze")?.outcome)
        assertFalse(clean.output.contains("[JmixMenuItemIcon]")) { clean.output }
        assertTrue(clean.output.contains("0 errors, 0 warnings, 0 infos, 1 in baseline. Report: ")) { clean.output }
        val json = projectDir.resolve("build/reports/jmix-lint/jmix-lint.json").readText()
        assertTrue(json.contains("\"findings\": []"))
        assertTrue(json.contains("\"baselined\": 1,\n    \"fixed\": 0\n"))
        assertTrue(json.contains("\"baselined\": [\n    {\n      \"module\": \":\",\n      \"ruleId\": \"JmixMenuItemIcon\""))
        val sarif = projectDir.resolve("build/reports/jmix-lint/jmix-lint.sarif").readText()
        assertTrue(sarif.contains("\"baselineState\": \"unchanged\""))

        writeMenuWithWarning("other-menu.xml")
        val failure = runner("jmixLint").buildAndFail()

        assertTrue(failure.output.contains("other-menu.xml:3:")) { failure.output }
        assertFalse(Regex("""com/company/menu\.xml:3:""").containsMatchIn(failure.output)) { failure.output }
        assertTrue(failure.output.contains("0 errors, 1 warnings, 0 infos, 1 in baseline. Report: ")) { failure.output }
        assertTrue(failure.output.contains("Jmix Lint found 1 problem(s) with severity WARNING or higher"))
    }

    @Test
    fun `says when findings of the baseline are no longer found`() {
        runner("jmixLintBaseline").build()
        projectDir.resolve("src/main/resources/com/company/menu.xml").writeText("<menu-config/>\n")

        val result = runner("jmixLint").build()

        assertTrue(result.output.contains("0 in baseline")) { result.output }
        assertTrue(result.output.contains("1 finding(s) of the baseline")) { result.output }
        assertTrue(result.output.contains("are no longer found. Run jmixLintBaseline to update it.")) { result.output }
    }

    @Test
    fun `the jmixLint baseline property names another baseline, which must exist`() {
        val missing = runner("jmixLint", "-PjmixLint.baseline=build/agent-baseline.json").buildAndFail()

        assertTrue(missing.output.contains("agent-baseline.json not found. Create it with jmixLintBaseline")) { missing.output }

        runner("jmixLintBaseline", "-PjmixLint.baseline=build/agent-baseline.json").build()

        assertTrue(projectDir.resolve("build/agent-baseline.json").isFile)
        assertFalse(projectDir.resolve("jmix-lint-baseline.json").exists())
        val result = runner("jmixLint", "-PjmixLint.baseline=build/agent-baseline.json").build()
        assertTrue(result.output.contains("1 in baseline")) { result.output }
        // Without the property, the default file, which doesn't exist: no baseline
        assertTrue(runner("jmixLint").buildAndFail().output.contains("[JmixMenuItemIcon]"))
    }

    @Test
    fun `the baseline option names another baseline for one run, before the property`() {
        val missing = runner("jmixLint", "--baseline=build/agent-baseline.json").buildAndFail()
        assertTrue(missing.output.contains("agent-baseline.json not found. Create it with jmixLintBaseline")) { missing.output }

        runner("jmixLintBaseline", "--baseline=build/agent-baseline.json", "-PjmixLint.baseline=build/other.json").build()

        assertTrue(projectDir.resolve("build/agent-baseline.json").isFile)
        assertFalse(projectDir.resolve("build/other.json").exists())
        val result = runner("jmixLint", "--baseline=build/agent-baseline.json", "-PjmixLint.baseline=build/other.json").build()
        assertTrue(result.output.contains("1 in baseline")) { result.output }
    }

    @Test
    fun `the jmixLint baseline property takes an absolute path`() {
        val file = projectDir.resolve("elsewhere/baseline.json")

        runner("jmixLintBaseline", "-PjmixLint.baseline=${file.absolutePath}").build()
        val result = runner("jmixLint", "-PjmixLint.baseline=${file.absolutePath}").build()

        assertTrue(file.isFile)
        assertTrue(result.output.contains("1 in baseline")) { result.output }
    }

    @Test
    fun `a baseline set in the extension must exist`() {
        projectDir.resolve("build.gradle").appendText("\njmixLint {\n    baseline = file('config/lint-baseline.json')\n}\n")

        val missing = runner("jmixLint").buildAndFail()

        assertTrue(missing.output.contains("lint-baseline.json not found")) { missing.output }
        runner("jmixLintBaseline").build()
        assertTrue(projectDir.resolve("config/lint-baseline.json").isFile)
        assertTrue(runner("jmixLint").build().output.contains("1 in baseline"))
    }

    @Test
    fun `jmixLint in the same run as jmixLintBaseline uses the new baseline`() {
        val result = runner("jmixLint", "jmixLintBaseline").build()

        val executed = result.tasks.map { it.path }
        assertTrue(executed.indexOf(":jmixLintBaseline") < executed.indexOf(":jmixLint")) { executed.toString() }
        assertTrue(result.output.contains("1 in baseline")) { result.output }
    }

    @Test
    fun `works with the configuration cache`() {
        runner("jmixLintBaseline", "--configuration-cache").build()
        runner("jmixLint", "--configuration-cache").build()

        val second = runner("jmixLint", "--configuration-cache").build()

        assertTrue(second.output.contains("Reusing configuration cache.")) { second.output }
        assertTrue(second.output.contains("1 in baseline")) { second.output }
    }

    @Test
    fun `a file that isn't a baseline fails the build`() {
        projectDir.resolve("jmix-lint-baseline.json").writeText("{\"findings\": []}\n")
        assertTrue(runner("jmixLint").buildAndFail().output.contains("isn't a Jmix Lint baseline"))

        projectDir.resolve("jmix-lint-baseline.json").writeText("not json")
        assertTrue(runner("jmixLint").buildAndFail().output.contains("isn't valid JSON"))
    }

    @Test
    fun `each module has its own baseline`() {
        projectDir.resolve("settings.gradle").writeText("rootProject.name = 'sample'\ninclude 'core'\n")
        projectDir.resolve("build.gradle").writeText("")
        projectDir.resolve("src").deleteRecursively()
        val coreDir = projectDir.resolve("core")
        coreDir.resolve("build.gradle").apply {
            parentFile.mkdirs()
            writeText("plugins {\n    id 'java'\n    id 'io.jmix.lint'\n}\n")
        }
        coreDir.resolve("src/main/resources/com/company/menu.xml").apply {
            parentFile.mkdirs()
            writeText(MENU_WITH_WARNING)
        }

        runner("jmixLintBaseline").build()
        val result = runner("jmixLint").build()

        val file = coreDir.resolve("jmix-lint-baseline.json").readText()
        assertTrue(file.contains("\"module\": \":core\""))
        // Relative to the module's directory, so that it matches from a composite too
        assertTrue(file.contains("\"file\": \"src/main/resources/com/company/menu.xml\"")) { file }
        assertTrue(result.output.contains("1 in baseline")) { result.output }
    }

    private fun writeMenuWithWarning(name: String) {
        projectDir.resolve("src/main/resources/com/company/$name").apply {
            parentFile.mkdirs()
            writeText(MENU_WITH_WARNING)
        }
    }

    private fun runner(vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDir)
        .withPluginClasspath()
        .withArguments(*arguments, "--stacktrace")
        .forwardOutput()

    private companion object {
        /** A menu item with an empty icon: a warning that needs no library */
        const val MENU_WITH_WARNING = "<menu-config xmlns=\"http://jmix.io/schema/flowui/menu\">\n    <item id=\"customers\">\n        <icon><svgIcon icon=\"\"/></icon>\n    </item>\n</menu-config>\n"
    }
}
