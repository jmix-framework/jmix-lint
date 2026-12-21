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

package io.jmix.lint.core.baseline

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintResult
import io.jmix.lint.core.Location
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.report.JsonReporter
import io.jmix.lint.core.report.SarifReporter
import io.jmix.lint.core.suppression.SuppressedFinding
import io.jmix.lint.core.suppression.Suppression
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BaselineTest {

    private val customer = finding("JmixInstanceName", "Customer.java", 10, "com.company.Customer", "No instance name")
    private val order = finding("JmixInstanceName", "Order.java", 12, "com.company.Order", "No instance name")

    @Test
    fun `findings the baseline records are baselined, the others are new`() {
        val result = Baseline.apply(result(customer, order), listOf(entry(customer)))

        assertEquals(listOf(order), result.findings)
        assertEquals(listOf(customer), result.baseline?.baselined)
        assertEquals(emptyList<BaselineEntry>(), result.baseline?.fixed)
    }

    @Test
    fun `a finding still matches when lines are added above it`() {
        val moved = customer.copy(location = Location("Customer.java", 25, 5))

        val result = Baseline.apply(result(moved), listOf(entry(customer)))

        assertEquals(emptyList<Finding>(), result.findings)
        assertEquals(listOf(moved), result.baseline?.baselined)
    }

    @Test
    fun `an entry that no finding matches is fixed`() {
        val result = Baseline.apply(result(order), listOf(entry(customer), entry(order)))

        assertEquals(emptyList<Finding>(), result.findings)
        assertEquals(listOf(entry(customer)), result.baseline?.fixed)
    }

    @Test
    fun `a finding beyond the number of entries with its key is new, the farthest from the entries, and says so`() {
        val first = finding("JmixDuplicatedMenuItem", "menu.xml", 5, "menu.xml#home", "Duplicate home")
        val second = first.copy(location = Location("menu.xml", 12, 5))

        val result = Baseline.apply(result(first, second), listOf(entry(first).copy(line = 10)))

        assertEquals(listOf(first.location), result.findings.map { it.location })
        assertEquals(
            "The baseline records 1 of the 2 findings with this message in `menu.xml#home`; which of them are new " +
                "can't be told.",
            result.findings.single().hint,
        )
        assertEquals(listOf(second), result.baseline?.baselined)
    }

    @Test
    fun `the note on an ambiguous match follows the rule's hint`() {
        val first = finding("JmixDuplicatedMenuItem", "menu.xml", 5, "menu.xml#home", "Duplicate home")
            .copy(hint = "Remove one of them.")
        val second = first.copy(location = Location("menu.xml", 12, 5))

        val result = Baseline.apply(result(first, second), listOf(entry(second)))

        assertTrue(result.findings.single().hint!!.startsWith("Remove one of them. The baseline records 1 of the 2")) {
            result.findings.single().hint
        }
        assertEquals(listOf(second), result.baseline?.baselined)
    }

    @Test
    fun `a finding whose key no entry has says nothing of the baseline`() {
        val first = finding("JmixDuplicatedMenuItem", "menu.xml", 5, "menu.xml#home", "Duplicate home")
        val other = finding("JmixDuplicatedMenuItem", "menu.xml", 8, "menu.xml#about", "Duplicate home")

        val result = Baseline.apply(result(first, other), listOf(entry(first)))

        assertEquals(listOf(other), result.findings)
    }

    @Test
    fun `a finding of another field with the same message is new, though an entry with that message is fixed`() {
        // Item 47 of the review: the field `missingBtn` was given a component of another type, `anotherBtn` added
        val missing = finding("JmixScreenControllerInjects", "View.java", 20, "com.company.View#missingBtn", "Not found")
        val wrongType = missing.copy(message = "Wrong type")
        val another = finding("JmixScreenControllerInjects", "View.java", 22, "com.company.View#anotherBtn", "Not found")

        val result = Baseline.apply(result(wrongType, another), listOf(entry(missing)))

        assertEquals(listOf(wrongType, another), result.findings)
        assertEquals(listOf(entry(missing)), result.baseline?.fixed)
        assertEquals(listOf(null, null), result.findings.map { it.hint })
    }

    @Test
    fun `among findings with one key, the one with the entry's very target matches first, then the nearest`() {
        val first = finding("JmixRule", "Setup.java", 20, "com.company.Setup#lambda\$setup\$0@20", "Wrong call")
        val second = finding("JmixRule", "Setup.java", 25, "com.company.Setup#lambda\$setup\$1@25", "Wrong call")
        // Nearer to the first by its line, but its target is the second's
        val recorded = entry(second).copy(line = 20)

        val result = Baseline.apply(result(first, second), listOf(recorded))

        assertEquals(listOf(first.location), result.findings.map { it.location })
        assertEquals(listOf(second), result.baseline?.baselined)
    }

    @Test
    fun `a changed message makes the finding new and its entry fixed`() {
        val icon = finding("JmixMenuItemIcon", "menu.xml", 9, "com/company/menu.xml#icon@9", "Icon has no child")
        val recorded = BaselineEntry("JmixMenuItemIcon", "menu.xml", "Old wording", "com/company/menu.xml#icon@9", 9)

        val result = Baseline.apply(result(icon), listOf(recorded))

        assertEquals(listOf(icon), result.findings)
        assertEquals(listOf(recorded), result.baseline?.fixed)
    }

    @Test
    fun `lines in the target don't count`() {
        val icon = finding("JmixMenuItemIcon", "menu.xml", 9, "com/company/menu.xml#icon@9", "Icon has no child")
        val recorded = BaselineEntry("JmixMenuItemIcon", "menu.xml", "Icon has no child", "com/company/menu.xml#icon@6", 6)

        val result = Baseline.apply(result(icon), listOf(recorded))

        assertEquals(emptyList<Finding>(), result.findings)
        assertEquals(listOf(icon), result.baseline?.baselined)
    }

    @Test
    fun `a target part after @ that isn't a line counts`() {
        val name = finding("JmixDesignTimeRoleDuplicatedName", "Role.java", 5, "com.company.Role@name", "Duplicate")
        val recorded = BaselineEntry("JmixDesignTimeRoleDuplicatedName", "Role.java", "Duplicate", "com.company.Role@code", 5)

        val result = Baseline.apply(result(name), listOf(recorded))

        assertEquals(listOf(name), result.findings)
        assertEquals(listOf(recorded), result.baseline?.fixed)
    }

    @Test
    fun `a lambda numbered anew still matches, one in another method is new`() {
        val renumbered = finding("JmixRule", "Setup.java", 30, "com.company.Setup#lambda\$setup\$1f1cf46b\$2@30", "Wrong call")
        val elsewhere = finding("JmixRule", "Setup.java", 40, "com.company.Setup#lambda\$init\$0@40", "Wrong call")
        val recorded = BaselineEntry("JmixRule", "Setup.java", "Wrong call", "com.company.Setup#lambda\$setup\$a0b1c2d3\$0@22", 22)

        val result = Baseline.apply(result(renumbered, elsewhere), listOf(recorded))

        assertEquals(listOf(elsewhere), result.findings)
        assertEquals(listOf(renumbered), result.baseline?.baselined)
    }

    @Test
    fun `stable targets keep the method a lambda is written in`() {
        assertEquals("com.company.Setup#lambda\$setup", Baseline.stableTarget("com.company.Setup#lambda\$setup\$0@20"))
        assertEquals("Setup#lambda\$onInit", Baseline.stableTarget("Setup#lambda\$onInit\$1f1cf46b\$12"))
        assertEquals("Setup#setup\$lambda", Baseline.stableTarget("Setup#setup\$lambda\$0"))
        assertEquals("Setup#setup\$lambda", Baseline.stableTarget("Setup#setup\$lambda-3@12"))
        assertEquals("Setup#setup\$lambda", Baseline.stableTarget("Setup#setup\$lambda\$0\$1"))
        assertEquals("Setup#init2", Baseline.stableTarget("Setup#init2"))
        assertEquals("menu.xml#icon", Baseline.stableTarget("menu.xml#icon@6"))
        assertEquals("com.company.Role@code", Baseline.stableTarget("com.company.Role@code"))
    }

    @Test
    fun `paths are relative to the module's directory, so that a baseline matches from a composite too`() {
        // Recorded from a composite that includes the build `addon`
        val fromComposite = customer.copy(location = Location("addon/core/Customer.java", 10, 5))
        val file = Baseline.render(result(fromComposite), "addon/core")
        assertTrue(file.contains("\"file\": \"Customer.java\"")) { file }

        // Checked from the build `addon` itself, where the module's directory is `core`
        val fromAddon = customer.copy(location = Location("core/Customer.java", 12, 5))
        val entry = BaselineEntry("JmixInstanceName", "Customer.java", "No instance name", "com.company.Customer", 10)
        val result = Baseline.apply(result(fromAddon), listOf(entry), "core")

        assertEquals(listOf(fromAddon), result.baseline?.baselined)
        assertEquals(listOf(fromAddon), Baseline.apply(result(fromAddon), listOf(entry.copy(file = "core/Customer.java"))).baseline?.baselined)
    }

    @Test
    fun `a file outside the module is recorded relative to the module's directory too`() {
        // A source directory beside the module's: the reports name it from the root project
        val shared = customer.copy(location = Location("shared/src/Customer.java", 10, 5))
        val file = Baseline.render(result(shared), "core")
        assertTrue(file.contains("\"file\": \"../shared/src/Customer.java\"")) { file }

        val entry = BaselineEntry("JmixInstanceName", "../shared/src/Customer.java", "No instance name", "com.company.Customer", 10)
        assertEquals(listOf(shared), Baseline.apply(result(shared), listOf(entry), "core").baseline?.baselined)
    }

    @Test
    fun `hints are neither compared nor recorded`() {
        val hinted = customer.copy(hint = "Did you mean `x`?")

        val result = Baseline.apply(result(hinted), listOf(entry(customer)))

        assertEquals(listOf(hinted), result.baseline?.baselined)
        assertFalse(Baseline.render(result).contains("hint"))
    }

    @Test
    fun `a finding of another rule or in a moved file is new`() {
        val otherRule = customer.copy(ruleId = "JmixEntityIdMissing")
        val moved = customer.copy(location = Location("model/Customer.java", 10, 5))

        val result = Baseline.apply(result(otherRule, moved), listOf(entry(customer)))

        assertEquals(listOf(otherRule, moved), result.findings)
        assertEquals(listOf(entry(customer)), result.baseline?.fixed)
    }

    @Test
    fun `the baseline file records every finding, those already baselined included, but not suppressed ones`() {
        val suppressed = SuppressedFinding(
            finding("JmixInstanceName", "Draft.java", 3, "com.company.Draft", "No instance name"),
            Suppression(Suppression.IN_SOURCE, "//noinspection JmixInstanceName"),
        )
        val baselined = Baseline.apply(result(customer, order).copy(suppressed = listOf(suppressed)), listOf(entry(customer)))

        val file = Baseline.render(baselined)

        assertTrue(file.contains("\"format\": 1"))
        assertTrue(file.contains("\"module\": \":core\""))
        assertTrue(file.indexOf("\"file\": \"Customer.java\"") in 0 until file.indexOf("\"file\": \"Order.java\"")) { file }
        assertTrue(file.contains("\"target\": \"com.company.Customer\",\n      \"message\": \"No instance name\""))
        assertFalse(file.contains("Draft.java"))
    }

    @Test
    fun `the reports tell new findings from baselined ones`() {
        val result = Baseline.apply(result(customer, order), listOf(entry(customer), entry(customer.copy(ruleId = "JmixGone"))))

        val json = JsonReporter.render(result)
        val sarif = SarifReporter.render(result)

        assertTrue(json.contains("\"warnings\": 1,"))
        assertTrue(json.contains("\"baselined\": 1,\n    \"fixed\": 1\n"))
        assertTrue(json.indexOf("\"file\": \"Order.java\"") < json.indexOf("\"baselined\": [")) { json }
        assertTrue(json.indexOf("\"file\": \"Customer.java\"") > json.indexOf("\"baselined\": [")) { json }
        assertTrue(sarif.contains("\"baselineState\": \"new\""))
        assertTrue(sarif.contains("\"baselineState\": \"unchanged\""))
    }

    @Test
    fun `without a baseline the reports have no baseline data`() {
        val result = result(customer)

        assertNull(result.baseline)
        assertFalse(JsonReporter.render(result).contains("baselined"))
        assertFalse(SarifReporter.render(result).contains("baselineState"))
    }

    private fun finding(ruleId: String, file: String, line: Int, target: String, message: String) =
        Finding(ruleId, Severity.WARNING, message, Location(file, line, 5), target)

    private fun entry(finding: Finding) =
        BaselineEntry(finding.ruleId, finding.location?.file, finding.message, finding.target, finding.location?.line)

    private fun result(vararg findings: Finding) = LintResult(
        rules = listOf(RuleInfo("JmixInstanceName", "Instance name", "Checks instance names")),
        findings = findings.toList(),
        ruleFailures = emptyList(),
        module = ":core",
    )
}
