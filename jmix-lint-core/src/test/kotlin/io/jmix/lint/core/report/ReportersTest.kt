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

package io.jmix.lint.core.report

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintResult
import io.jmix.lint.core.Location
import io.jmix.lint.core.RuleFailure
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.suppression.Suppression
import io.jmix.lint.core.suppression.SuppressedFinding
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Path

class ReportersTest {

    private val result = LintResult(
        rules = listOf(RuleInfo("JmixTestRule", "Test rule", "Reports test problems", Severity.ERROR)),
        findings = listOf(
            Finding(
                ruleId = "JmixTestRule",
                severity = Severity.ERROR,
                message = "Bad \"value\"\nhere",
                location = Location("src/main/resources/my app/view.xml", 7, 3),
                target = "com.company.Customer#name",
            )
        ),
        ruleFailures = listOf(RuleFailure("JmixBrokenRule", "java.lang.IllegalStateException: boom")),
        module = ":core",
        suppressed = listOf(
            SuppressedFinding(
                Finding("JmixTestRule", Severity.ERROR, "Suppressed", Location("src/main/java/A.java", 3, 5)),
                Suppression(Suppression.IN_SOURCE, "//noinspection JmixTestRule"),
            )
        ),
        warnings = listOf("Unknown rule id 'JmixTypo' in disabledRules"),
    )

    @Test
    fun `json report contains summary findings and rule failures`() {
        val json = JsonReporter.render(result)

        assertContains(json, "\"errors\": 1")
        assertContains(json, "\"message\": \"Bad \\\"value\\\"\\nhere\"")
        assertContains(json, "\"file\": \"src/main/resources/my app/view.xml\"")
        assertContains(json, "\"line\": 7")
        assertContains(json, "\"ruleId\": \"JmixBrokenRule\"")
        assertContains(json, "\"module\": \":core\",\n      \"ruleId\": \"JmixTestRule\"")
        assertContains(json, "\"suppressed\": 1\n")
        assertContains(json, "\"marker\": \"//noinspection JmixTestRule\"")
        assertContains(json, "\"kind\": \"inSource\"")
        assertContains(json, "\"message\": \"Unknown rule id 'JmixTypo' in disabledRules\"")
    }

    @Test
    fun `reports carry the hint of a finding`() {
        val hinted = LintResult(
            rules = result.rules,
            findings = listOf(Finding("JmixTestRule", Severity.WARNING, "Not found", Location("A.java", 1, 1), hint = "Did you mean `b`?")),
            ruleFailures = emptyList(),
        )

        assertContains(JsonReporter.render(hinted), "\"message\": \"Not found\",\n      \"hint\": \"Did you mean `b`?\"")
        assertContains(SarifReporter.render(hinted), "\"properties\": {\n            \"hint\": \"Did you mean `b`?\"")
        assertTrue("hint" !in JsonReporter.render(result))
    }

    @Test
    fun `console prints errors first, at most the given number, then how many more of each severity`() {
        fun finding(ruleId: String, severity: Severity, file: String, line: Int, hint: String? = null) =
            Finding(ruleId, severity, "m", Location(file, line, 1), hint = hint)
        val result = LintResult(
            emptyList(),
            listOf(
                finding("JmixZ", Severity.WARNING, "A.java", 1, hint = "h"),
                finding("JmixB", Severity.ERROR, "B.java", 5),
                finding("JmixZ", Severity.WARNING, "C.java", 2),
                finding("JmixC", Severity.INFO, "A.java", 3),
                finding("JmixZ", Severity.WARNING, "D.java", 4),
            ),
            emptyList(),
        )

        // Absolute paths, which IDE consoles link
        assertEquals(
            listOf(
                "",
                "${at("B.java")}:5:1: ERROR [JmixB] m",
                "",
                "${at("A.java")}:1:1: WARNING [JmixZ] m",
                "    Hint: h",
                "",
                "Jmix Lint: 3 more findings not printed (maxPrintedFindings = 2): 2 warnings, 1 info.",
            ),
            ConsoleReporter.findingLines(result, 2, ROOT),
        )
        // 0 prints all, as does a number at least as large; the hint is a line of its own, and an empty line
        // comes before each finding and after the last
        assertEquals(12, ConsoleReporter.findingLines(result, 0, ROOT).size)
        assertEquals(ConsoleReporter.findingLines(result, 0, ROOT), ConsoleReporter.findingLines(result, 5, ROOT))
        assertEquals("${at("C.java")}:2:1: WARNING [JmixZ] m", ConsoleReporter.findingLines(result, 0, ROOT)[6])
    }

    @Test
    fun `console prints hints without backticks`() {
        val hinted = Finding("JmixH", Severity.ERROR, "m", Location("B.java", 1, 1), hint = "Did you mean `name`?")

        assertEquals(
            listOf("", "${at("B.java")}:1:1: ERROR [JmixH] m", "    Hint: Did you mean name?", ""),
            ConsoleReporter.findingLines(LintResult(emptyList(), listOf(hinted), emptyList()), 0, ROOT),
        )
    }

    /** The absolute path of a file of the project at [ROOT], as the console prints it. */
    private fun at(file: String): String = ROOT.resolve(file).toAbsolutePath().normalize().toString()

    @Test
    fun `combined reports of several modules`() {
        val rule = RuleInfo("JmixTestRule", "Test rule", "Reports test problems")
        fun finding(file: String, line: Int) = Finding("JmixTestRule", Severity.WARNING, "m", Location(file, line, 1))
        val web = LintResult(listOf(rule), listOf(finding("web/A.java", 1)), listOf(RuleFailure("JmixTestRule", "boom")), ":web")
        val core = io.jmix.lint.core.baseline.Baseline.apply(
            LintResult(listOf(rule), listOf(finding("core/B.java", 7), finding("core/A.java", 2)), emptyList(), ":core"),
            listOf(io.jmix.lint.core.baseline.BaselineEntry("JmixTestRule", "core/B.java", "m", null, 7)),
        )

        val json = JsonReporter.renderAll(listOf(web, core), ":")
        val sarif = SarifReporter.renderAll(listOf(web, core))

        assertContains(json, "\"modules\": [\n    {\n      \"module\": \":web\",\n      \"errors\": 0,\n      \"warnings\": 1,")
        assertContains(json, "\"warnings\": 2,\n    \"infos\": 0,\n    \"suppressed\": 0,\n    \"baselined\": 1,\n    \"fixed\": 0\n")
        // By file across the modules: core/A.java before web/A.java
        assertTrue(json.indexOf("\"file\": \"core/A.java\"") < json.indexOf("\"file\": \"web/A.java\"")) { json }
        assertContains(json, "\"module\": \":web\",\n      \"ruleId\": \"JmixTestRule\",\n      \"message\": \"boom\"")
        assertContains(json, "\"rules\": [\n    \"JmixTestRule\"\n  ]")
        assertEquals(2, Regex("\"driver\"").findAll(sarif).count())
        assertEquals(listOf("core/A.java", "web/A.java"), CombinedResults.merge(listOf(web, core), ":").findings.map { it.location?.file })
    }

    @Test
    fun `json report of an empty result has empty lists`() {
        val json = JsonReporter.render(LintResult(emptyList(), emptyList(), emptyList()))

        assertContains(json, "\"findings\": []")
        assertContains(json, "\"ruleFailures\": []")
    }

    @Test
    fun `sarif report uses relative uris and rule indexes`() {
        val sarif = SarifReporter.render(result)

        assertContains(sarif, "\"version\": \"2.1.0\"")
        assertContains(sarif, "\"level\": \"error\"")
        assertContains(sarif, "\"uri\": \"src/main/resources/my%20app/view.xml\"")
        assertContains(sarif, "\"uriBaseId\": \"%SRCROOT%\"")
        assertContains(sarif, "\"ruleIndex\": 0")
        assertContains(sarif, "\"fullyQualifiedName\": \"com.company.Customer#name\"")
        assertContains(sarif, "\"executionSuccessful\": false")
        assertContains(sarif, "\"properties\": {\n        \"module\": \":core\"")
        assertContains(sarif, "\"suppressions\": [\n            {\n              \"kind\": \"inSource\"")
        assertContains(sarif, "\"toolConfigurationNotifications\": [\n            {\n              \"level\": \"warning\"")
    }

    private fun assertContains(text: String, expected: String) {
        assertTrue(text.contains(expected)) { "Expected to find\n$expected\nin\n$text" }
    }

    private companion object {
        val ROOT: Path = Path.of("project")
    }
}
