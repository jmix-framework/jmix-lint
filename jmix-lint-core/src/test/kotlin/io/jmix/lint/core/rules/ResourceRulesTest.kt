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

import io.jmix.lint.core.Severity
import io.jmix.lint.core.rules.RuleFixtures.assertMatchesExpectations
import io.jmix.lint.core.rules.fetchplan.AttributeNotExistsInFetchPlanRule
import io.jmix.lint.core.rules.fetchplan.DuplicateFetchPlanNameRule
import io.jmix.lint.core.rules.fetchplan.DuplicateFetchPlanPropertyRule
import io.jmix.lint.core.rules.fetchplan.FetchPlanClassAttributeRule
import io.jmix.lint.core.rules.fetchplan.FetchPlanEntityReferenceRule
import io.jmix.lint.core.rules.fetchplan.FetchPlanNameAttributeRule
import io.jmix.lint.core.rules.fetchplan.UnnecessaryFetchPlanPropertyRule
import io.jmix.lint.core.rules.menu.DuplicatedMenuItemRule
import io.jmix.lint.core.rules.menu.MenuItemIconRule
import io.jmix.lint.core.rules.messages.DataModelLocalizedMessageMissingRule
import io.jmix.lint.core.rules.messages.DuplicateMessageKeyRule
import io.jmix.lint.core.rules.messages.MissingMessagePropertyFileRule
import io.jmix.lint.core.rules.xml.MalformedXmlRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class ResourceRulesTest {

    @Test
    fun `duplicated menu items`() {
        val messages = assertMatchesExpectations(DuplicatedMenuItemRule(), "menu").map { it.message }.toSet()

        assertEquals(
            setOf(
                "Menu already contains menu item Order.list",
                "Menu already contains menu item customers",
                "Menu already contains menu item reports",
            ),
            messages,
        )
    }

    @Test
    fun `menu item icons`() {
        val messages = assertMatchesExpectations(MenuItemIconRule(), "menu").map { it.message }.toSet()

        assertEquals(setOf("<icon> tag should have exactly one subtag", "Icon attribute can not be empty"), messages)
    }

    @Test
    fun `menu item icons before Jmix 2_8, infos`(@TempDir dir: Path, @TempDir withoutJmix: Path) {
        // Before Jmix 2.8 MenuConfig reads only the icon attribute of a menu item
        val classes = RuleFixtures.copyClassesWithout(setOf("io.jmix.flowui.menu.MenuConfig"), dir)

        val findings = RuleFixtures.run(MenuItemIconRule(), "menu", classes)

        val current = RuleFixtures.run(MenuItemIconRule(), "menu")
        assertEquals(current.map { it.target }, findings.map { it.target })
        // Without jmix-flowui on the classpath the latest version
        assertEquals(current, RuleFixtures.run(MenuItemIconRule(), "menu", listOf(withoutJmix)))
        assertEquals(setOf(Severity.INFO), findings.map { it.severity }.toSet())
        assertEquals(
            setOf("This Jmix ignores `<icon>` elements in the menu, which Jmix 2.8 added: give the item an `icon` attribute instead."),
            findings.map { it.hint }.toSet(),
        )
    }

    @Test
    fun `configuration file that is not well-formed XML`() {
        val finding = assertMatchesExpectations(MalformedXmlRule(), "malformed").single()

        assertTrue(finding.message.startsWith("File is not well-formed XML: ")) { finding.message }
        assertEquals("io/jmix/lint/fixtures/malformed/menu.xml", finding.target)
        assertEquals(emptyList<Any>(), RuleFixtures.run(MalformedXmlRule(), "menu"))
        assertEquals(emptyList<Any>(), RuleFixtures.run(MalformedXmlRule(), "fetchplans"))
    }

    @Test
    fun `fetch plan without class or entity`() {
        assertMatchesExpectations(FetchPlanClassAttributeRule(), "fetchplans")
    }

    @Test
    fun `fetch plan or property without name`() {
        assertMatchesExpectations(FetchPlanNameAttributeRule(), "fetchplans")
    }

    @Test
    fun `duplicate fetch plan property`() {
        val messages = assertMatchesExpectations(DuplicateFetchPlanPropertyRule(), "fetchplans").map { it.message }.toSet()

        assertEquals(setOf("Property \"email\" is declared more than once", "Property \"number\" is declared more than once"), messages)
    }

    @Test
    fun `duplicate fetch plan name, by entity name and by class`() {
        assertMatchesExpectations(DuplicateFetchPlanNameRule(), "fetchplans")
    }

    @Test
    fun `duplicate message key across bundles`() {
        val messages = assertMatchesExpectations(DuplicateMessageKeyRule(), "messages").map { it.message }.toSet()

        assertEquals(
            setOf("Message property 'greeting' conflicts with property with the same key in file 'messages.properties'"),
            messages,
        )
    }

    @Test
    fun `message pack without a locale file`() {
        val findings = assertMatchesExpectations(MissingMessagePropertyFileRule(), "messages")

        assertEquals("Missing message property file(s): 'messages_ru'.", findings.single().message)
    }

    @Test
    fun `fetch plan property that does not point to an entity`() {
        val messages = assertMatchesExpectations(FetchPlanEntityReferenceRule(), "planrefs").map { it.message }.toSet()

        assertEquals(
            setOf(
                "Property \"email\" does not point to entity",
                "Property \"unknown\" does not point to entity",
                "Property \"name\" does not point to entity",
                "Property \"comment\" does not point to entity",
                "Property \"number\" does not point to entity",
                "Property \"rank\" does not point to entity",
                "Property \"quantity\" does not point to entity",
            ),
            messages,
        )
    }

    @Test
    fun `fetch plan property that the extended fetch plan includes`() {
        val messages = assertMatchesExpectations(UnnecessaryFetchPlanPropertyRule(), "planrefs").map { it.message }.toSet()

        assertTrue("Property \"name\" is already included into \"_base\" fetch plan" in messages) { messages.toString() }
        assertTrue("Property \"rank\" is already included into \"customer-instance\" fetch plan" in messages) { messages.toString() }
        assertTrue("Property \"email\" is already included into \"customer-shared\" fetch plan" in messages) { messages.toString() }
        assertTrue("Property \"order\" is already included into \"line-full\" fetch plan" in messages) { messages.toString() }
        assertTrue("Property \"product\" is already included into \"_instance_name\" fetch plan" in messages) { messages.toString() }
    }

    @Test
    fun `attribute bound to a data container that its fetch plan doesn't load`() {
        val messages = assertMatchesExpectations(AttributeNotExistsInFetchPlanRule(), "planattrs").map { it.message }.toSet()

        assertEquals(setOf("This attribute is not included into the fetch plan"), messages)
    }

    @Test
    fun `fetch plans of add-ons on the classpath`(@TempDir dir: Path) {
        val addon = mapOf(
            "io/jmix/lintaddon/module.properties" to "jmix.core.fetch-plans-config = io/jmix/lintaddon/fetch-plans.xml\n",
            "io/jmix/lintaddon/fetch-plans.xml" to """
                <fetchPlans xmlns="http://jmix.io/schema/core/fetch-plans">
                    <fetchPlan entity="px_Customer" name="customer-addon" extends="_instance_name">
                        <property name="email"/>
                        <property name="group" fetchPlan="group-addon"/>
                    </fetchPlan>
                    <fetchPlan class="io.jmix.lint.fixtures.planaddonlib.PxGroup" name="group-addon" extends="_instance_name"/>
                </fetchPlans>
            """.trimIndent(),
        )

        val findings = RuleFixtures.assertMatchesExpectationsOnClasspath(
            AttributeNotExistsInFetchPlanRule(), "planaddon", emptyList(), listOf("planaddonlib"), dir, libraryFiles = addon,
        )

        assertEquals(
            "`customer-addon` is a fetch plan of an add-on or of another module: give the data container `customerDc` an " +
                "inline `<fetchPlan extends=\"customer-addon\">` with `phone` instead of the `fetchPlan` attribute.",
            findings.single { it.location?.line == 29 }.hint,
        )
        // Without the add-on its fetch plans aren't known, and nothing loaded through them is reported
        assertTrue(RuleFixtures.run(AttributeNotExistsInFetchPlanRule(), "planaddon").isEmpty())
    }

    @Test
    fun `entity, attribute and enum constant without a localized message`() {
        val messages = assertMatchesExpectations(DataModelLocalizedMessageMissingRule(), "localization").map { it.message }.toSet()

        assertEquals(
            setOf(
                "Localized message not found for entity attribute \"email\"",
                "Localized message not found for entity attribute \"fullName\"",
                "Localized message not found for entity class \"LcOrder\"",
                "Localized message not found for entity attribute \"code\"",
                "Localized message not found for entity attribute \"value\"",
                "Localized message not found for entity attribute \"shown\"",
                "Localized message not found for enum attribute \"CLOSED\"",
                "Localized message not found for entity attribute \"title\"",
            ),
            messages,
        )
    }
}
