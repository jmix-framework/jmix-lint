package io.jmix.lint.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.nio.file.Path

class LintEngineTest {

    private val context = LintContext(projectDir = Path.of("project"), classesDirs = emptyList())

    @Test
    fun `sorts findings by file and line`() {
        val rule = fixedRule(
            "JmixRuleA",
            Finding("JmixRuleA", Severity.WARNING, "second", Location("b/B.java", 3)),
            Finding("JmixRuleA", Severity.ERROR, "first", Location("a/A.java", 10)),
        )

        val result = LintEngine(listOf(rule)).run(context)

        assertEquals(listOf("first", "second"), result.findings.map { it.message })
    }

    @Test
    fun `reports identical findings once`() {
        val finding = Finding("JmixRuleA", Severity.WARNING, "in finally", Location("a/A.java", 5), "a.A#save")
        val rule = fixedRule("JmixRuleA", finding, finding.copy(), finding.copy(location = Location("a/A.java", 6)))

        val result = LintEngine(listOf(rule)).run(context)

        assertEquals(listOf(5, 6), result.findings.map { it.location?.line })
    }

    @Test
    fun `skips disabled rules`() {
        val enabled = fixedRule("JmixEnabled", Finding("JmixEnabled", Severity.ERROR, "reported"))
        val disabled = fixedRule("JmixDisabled", Finding("JmixDisabled", Severity.ERROR, "not reported"))

        val result = LintEngine(listOf(enabled, disabled)).run(context, disabledRules = setOf("JmixDisabled"))

        assertEquals(listOf("JmixEnabled"), result.rules.map { it.id })
        assertEquals(listOf("reported"), result.findings.map { it.message })
    }

    @Test
    fun `records a crashing rule and keeps running the others`() {
        val crashing = object : Rule {
            override val info = RuleInfo("JmixCrashing", "Crashing", "Always fails")
            override fun check(context: LintContext): List<Finding> = throw IllegalStateException("boom")
        }
        val working = fixedRule("JmixWorking", Finding("JmixWorking", Severity.INFO, "still reported"))

        val result = LintEngine(listOf(crashing, working)).run(context)

        assertEquals(listOf("JmixCrashing"), result.ruleFailures.map { it.ruleId })
        assertEquals(listOf("still reported"), result.findings.map { it.message })
    }

    @Test
    fun `selects findings at or above a severity`() {
        val rule = fixedRule(
            "JmixRule",
            Finding("JmixRule", Severity.INFO, "info"),
            Finding("JmixRule", Severity.WARNING, "warning"),
            Finding("JmixRule", Severity.ERROR, "error"),
        )

        val result = LintEngine(listOf(rule)).run(context)

        assertEquals(listOf("error", "warning"), result.findingsAtLeast(Severity.WARNING).map { it.message }.sorted())
        assertEquals(1, result.count(Severity.INFO))
    }

    @Test
    fun `makes paths relative to the root project`() {
        val rootDir = Path.of("project").toAbsolutePath()
        val coreDir = rootDir.resolve("modules/core")
        val root = LintContext(rootDir, emptyList())
        val core = LintContext(coreDir, emptyList(), module = ":core", moduleDir = "modules/core")

        assertEquals("src/main/java/A.java", root.relativePath(rootDir.resolve("src/main/java/A.java")))
        assertEquals("modules/core/src/main/java/A.java", core.relativePath(coreDir.resolve("src/main/java/A.java")))
    }

    @Test
    fun `passes the module to the result`() {
        val context = LintContext(Path.of("project"), emptyList(), module = ":core", moduleDir = "core")

        assertEquals(":core", LintEngine(emptyList()).run(context).module)
    }

    private fun fixedRule(id: String, vararg findings: Finding): Rule = object : Rule {
        override val info = RuleInfo(id, "Rule $id", "Test rule")
        override fun check(context: LintContext): List<Finding> = findings.toList()
    }
}
