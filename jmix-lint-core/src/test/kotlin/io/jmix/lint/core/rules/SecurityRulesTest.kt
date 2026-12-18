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

package io.jmix.lint.core.rules

import io.jmix.lint.core.rules.RuleFixtures.assertMatchesExpectations
import io.jmix.lint.core.rules.security.DataLoadInRowLevelPredicateRule
import io.jmix.lint.core.rules.security.DesignTimeRoleEntityAttributePolicyRule
import io.jmix.lint.core.rules.security.DesignTimeRoleExcessPermissionRule
import io.jmix.lint.core.rules.security.DesignTimeRoleScreenPolicyRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SecurityRulesTest {

    @Test
    fun `attribute both viewed and modified`() {
        val messages = assertMatchesExpectations(DesignTimeRoleEntityAttributePolicyRule(), "roles").map { it.message }.toSet()

        assertEquals(setOf("Attribute name cannot be VIEW and MODIFY at the same time."), messages)
    }

    @Test
    fun `wildcard with other values`() {
        val messages = assertMatchesExpectations(DesignTimeRoleExcessPermissionRule(), "roles").map { it.message }.toSet()

        assertEquals(setOf("Policy contains \"*\" - other permissions are redundant."), messages)
    }

    @Test
    fun `menu item of a view the role doesn't grant`() {
        val messages = assertMatchesExpectations(DesignTimeRoleScreenPolicyRule(), "roles").map { it.message }.toSet()

        assertEquals(
            setOf(
                "View rl_orders contained in @MenuPolicy must be in @ViewPolicy.",
                "View rl_Product.list contained in @MenuPolicy must be in @ViewPolicy.",
                "View rl_Id.list contained in @MenuPolicy must be in @ViewPolicy.",
            ),
            messages,
        )
    }

    @Test
    fun `menu items of add-ons on the classpath`(@TempDir dir: Path) {
        val jar = dir.resolve("addon.jar")
        ZipOutputStream(Files.newOutputStream(jar)).use { zip ->
            zip.entry("io/jmix/lintaddon/module.properties", "jmix.ui.menu-config = /io/jmix/lintaddon/menu.xml\n")
            zip.entry("io/jmix/lintaddon/menu.xml", menu("""<item view="addon_Thing.list"/>"""))
        }
        val classes = dir.resolve("classes")
        Files.createDirectories(classes.resolve("io/jmix/lintother"))
        Files.writeString(classes.resolve("io/jmix/lintother/module.properties"), "jmix.ui.menu-config = +io/jmix/lintother/menu.xml\n")
        Files.writeString(
            classes.resolve("io/jmix/lintother/menu.xml"),
            menu("""<item view="addon_Other.list"/><item id="addon_granted" view="addon_Granted.list"/>"""),
        )

        val messages = assertMatchesExpectations(DesignTimeRoleScreenPolicyRule(), "rolesaddon", libraries = listOf(jar, classes))
            .map { it.message }.toSet()

        assertEquals(
            setOf(
                "View addon_Thing.list contained in @MenuPolicy must be in @ViewPolicy.",
                "View addon_Other.list contained in @MenuPolicy must be in @ViewPolicy.",
            ),
            messages,
        )
        // Menu items that aren't found are skipped
        assertTrue(RuleFixtures.run(DesignTimeRoleScreenPolicyRule(), "rolesaddon").isEmpty())
    }

    private fun ZipOutputStream.entry(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray())
        closeEntry()
    }

    private fun menu(items: String) =
        """<menu-config xmlns="http://jmix.io/schema/flowui/menu"><menu id="addon" title="Add-on">$items</menu></menu-config>"""

    @Test
    fun `data load in a row-level predicate policy`() {
        val findings = assertMatchesExpectations(DataLoadInRowLevelPredicateRule(), "rowlevel")

        assertEquals(
            "Data is loaded inside a row-level predicate policy. The predicate runs for every row, which may cause " +
                "N+1 queries; consider a @JpqlRowLevelPolicy instead",
            findings.first().message,
        )
    }
}
