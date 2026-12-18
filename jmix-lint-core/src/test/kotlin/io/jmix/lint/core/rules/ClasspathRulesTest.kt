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

import io.jmix.lint.core.Rule
import io.jmix.lint.core.rules.entity.ReplaceEntityInSameProjectRule
import io.jmix.lint.core.rules.entity.UniqueEntityNameRule
import io.jmix.lint.core.rules.entity.UniqueTableNameRule
import io.jmix.lint.core.rules.entity.UnknownPropertyDatatypeRule
import io.jmix.lint.core.rules.reports.DesignTimeReportsRule
import io.jmix.lint.core.rules.security.DesignTimeRoleAbsentScreenRule
import io.jmix.lint.core.rules.security.DesignTimeRoleDuplicatedCodeRule
import io.jmix.lint.core.rules.security.DesignTimeRoleDuplicatedNameRule
import io.jmix.lint.core.rules.view.ViewControllerRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/**
 * Rules that compare the module's classes with those of its compile classpath. The module is the cpapp fixture
 * package; cpmodule and cpweb are other modules of the build (cpweb with an application class), cplib an add-on jar.
 */
class ClasspathRulesTest {

    @TempDir
    lateinit var tempDir: Path

    private fun check(rule: Rule): Set<String> =
        RuleFixtures.assertMatchesExpectationsOnClasspath(rule, "cpapp", listOf("cpmodule", "cpweb"), listOf("cplib"), tempDir)
            .map { it.message }.toSet()

    @Test
    fun `entity names`() {
        assertEquals(setOf("Entity name already exists"), check(UniqueEntityNameRule()))
    }

    @Test
    fun `table names`() {
        assertEquals(setOf("Entity with the same table name already exists"), check(UniqueTableNameRule()))
    }

    @Test
    fun `replaced entities of the project`() {
        assertEquals(setOf("Entity should not replace an entity from the same project"), check(ReplaceEntityInSameProjectRule()))
    }

    @Test
    fun `property datatypes`() {
        assertEquals(setOf("Datatype 'ca_unknown' not found", "Datatype 'ca_kt_unknown' not found"), check(UnknownPropertyDatatypeRule()))
    }

    @Test
    fun `role codes and names`() {
        assertEquals(
            setOf(
                "Code cpm-manager is already used by io.jmix.lint.fixtures.cpmodule.CmManagerRole",
                "Code cpl-auditor is already used by io.jmix.lint.fixtures.cplib.ClAuditorRole",
            ),
            check(DesignTimeRoleDuplicatedCodeRule()),
        )
        assertEquals(
            setOf("Name Library auditor is already used by io.jmix.lint.fixtures.cplib.ClAuditorRole"),
            check(DesignTimeRoleDuplicatedNameRule()),
        )
    }

    @Test
    fun `menu items and views of role policies`() {
        assertEquals(
            setOf(
                "View ca_Ghost.list does not exist.",
                "Menu item ca_nothing does not exist.",
                "View ca_Missing.list does not exist.",
                "View ca_kt_missing does not exist.",
            ),
            check(DesignTimeRoleAbsentScreenRule()),
        )
    }

    @Test
    fun `report codes`() {
        assertEquals(setOf("Code cpl-sales is already used by io.jmix.lint.fixtures.cplib.ClSalesReport"), check(DesignTimeReportsRule()))
    }

    @Test
    fun `view routes`() {
        assertEquals(
            setOf(
                "Duplicated @Route value \"cp-orders\". See io.jmix.lint.fixtures.cpapp.CaKtOrderListView",
                "Duplicated @Route value \"cp-orders\". See io.jmix.lint.fixtures.cpapp.CaOrderListView",
            ),
            check(ViewControllerRule()),
        )
    }
}
