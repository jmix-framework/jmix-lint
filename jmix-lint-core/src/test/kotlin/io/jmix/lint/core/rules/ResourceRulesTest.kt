package io.jmix.lint.core.rules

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

class ResourceRulesTest {

    @Test
    fun `duplicated menu items`() {
        val messages = assertMatchesExpectations(DuplicatedMenuItemRule(), "menu").map { it.message }.toSet()

        assertEquals(setOf("Menu already contains menu item Order.list", "Menu already contains menu item customers"), messages)
    }

    @Test
    fun `menu item icons`() {
        val messages = assertMatchesExpectations(MenuItemIconRule(), "menu").map { it.message }.toSet()

        assertEquals(setOf("<icon> tag should have exactly one subtag", "Icon attribute can not be empty"), messages)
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
