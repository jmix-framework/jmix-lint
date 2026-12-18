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

package io.jmix.lint.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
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
    fun `resolves the files of locations back to paths`() {
        val rootDir = Path.of("project").toAbsolutePath()
        val coreDir = rootDir.resolve("modules/core")
        val core = LintContext(coreDir, emptyList(), module = ":core", moduleDir = "modules/core")
        val file = coreDir.resolve("src/main/java/A.java")

        assertEquals(file, core.resolve(core.relativePath(file)))
        assertEquals(null, core.resolve("other/src/main/java/A.java"))
    }

    @Test
    fun `warns about unknown rule ids in disabledRules`() {
        val rule = fixedRule("JmixKnown")

        val result = LintEngine(listOf(rule)).run(context, disabledRules = setOf("JmixKnown", "JmixTypo"))

        assertEquals(listOf("Unknown rule id 'JmixTypo' in disabledRules"), result.warnings)
    }

    @Test
    fun `suppresses findings in properties files like IntelliJ IDEA`(@TempDir dir: Path) {
        val file = dir.resolve("messages.properties")
        Files.writeString(
            file,
            """
            # suppress inspection "JmixFileWide" for whole file

            first=1
            # suppress inspection "JmixSecond"
            second=2
            # suppress inspection "JmixFileWide"
            third=3
            """.trimIndent(),
        )
        val context = LintContext(dir, emptyList(), resourceDirs = listOf(dir))
        fun at(ruleId: String, line: Int) = Finding(ruleId, Severity.WARNING, "$ruleId@$line", Location("messages.properties", line))
        val rule = object : Rule {
            override val info = RuleInfo("JmixProperties", "Properties", "Test")
            override fun check(context: LintContext) = listOf(
                at("JmixFileWide", 3),
                at("JmixFileWide", 5),
                at("JmixSecond", 5),
                at("JmixSecond", 7),
                at("JmixOther", 5),
            )
        }

        val result = LintEngine(listOf(rule)).run(context)

        assertEquals(listOf("JmixOther@5", "JmixSecond@7"), result.findings.map { it.message })
        assertEquals(
            listOf(
                "JmixFileWide@3 by # suppress inspection \"JmixFileWide\" for whole file",
                "JmixFileWide@5 by # suppress inspection \"JmixFileWide\" for whole file",
                "JmixSecond@5 by # suppress inspection \"JmixSecond\"",
            ),
            result.suppressed.map { "${it.finding.message} by ${it.suppression.marker}" },
        )
        assertTrue(result.suppressed.all { it.suppression.kind == "inSource" })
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
