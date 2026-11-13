package io.jmix.lint.core.report

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintResult
import io.jmix.lint.core.Location
import io.jmix.lint.core.RuleFailure
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.suppression.Suppression
import io.jmix.lint.core.suppression.SuppressedFinding
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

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
}
