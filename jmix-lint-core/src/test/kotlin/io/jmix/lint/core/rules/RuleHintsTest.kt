package io.jmix.lint.core.rules

import io.jmix.lint.core.Finding
import io.jmix.lint.core.Rule
import io.jmix.lint.core.rules.code.IncorrectCreateEntityRule
import io.jmix.lint.core.rules.entity.IndexOfMissingColumnRule
import io.jmix.lint.core.rules.entity.UnknownPropertyDatatypeRule
import io.jmix.lint.core.rules.fetchplan.AttributeNotExistsInFetchPlanRule
import io.jmix.lint.core.rules.messages.DataModelLocalizedMessageMissingRule
import io.jmix.lint.core.rules.security.DesignTimeRoleAbsentScreenRule
import io.jmix.lint.core.rules.view.IncorrectCreateUiComponentRule
import io.jmix.lint.core.rules.view.InvalidEventHandlerRule
import io.jmix.lint.core.rules.view.InvalidInstalledDelegateRule
import io.jmix.lint.core.rules.view.PropertyFilterOperationRule
import io.jmix.lint.core.rules.view.ScreenControllerInjectsRule
import io.jmix.lint.core.rules.view.UiControllerClassAnnotationsRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/** The hints ([Finding.hint]) of the rules whose messages don't say what a fix needs. */
class RuleHintsTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `installed delegates name the subjects of the target, or its ids`() {
        val hints = hints(InvalidInstalledDelegateRule(), "flowinstalls")

        assertEquals("Valid subjects of `io.jmix.flowui.kit.component.button.JmixButton`: `labelGenerator`.", hints["unknownGenerator"])
        assertEquals(
            "Valid subjects of `io.jmix.flowui.component.grid.DataGridColumn`: `partNameGenerator`, `tooltipGenerator`.",
            hints["ordersGridNumberUnknownGenerator"],
        )
        assertEquals("Valid subjects of `io.jmix.flowui.model.DataContext`: `saveDelegate`.", hints["unknownDelegate"])
        // The target isn't found: the hint is on that finding, and names the parts of the grid
        assertEquals(
            "Valid parts of `ordersGrid`: `create`, `customer.name`, `emptyLabel`, `number`, `ordersMenu`, `ordersMenuItem`, `total`.",
            hints["ordersGridMissingColumnTooltipGenerator"],
        )

        val injects = hints(InvalidInstalledDelegateRule(), "flowinjects")
        assertEquals("Valid data container ids: `customersDc`.", injects["missingDcItemPropertyChange"])
        assertTrue(
            injects["customersDcItemPropertyChange"]!!.endsWith("has no delegates to install; handle its events with `@Subscribe`.")
        ) { injects.toString() }
    }

    @Test
    fun `event handlers name the ids of the descriptor`() {
        val hints = hints(InvalidEventHandlerRule(), "flowviews")

        assertEquals("Valid component ids: `customersDataGrid`, `saveKtBtn`.", hints["onMissingKtBtnClick"])
        assertTrue(hints["onMissingDlPreLoad"]!!.startsWith("Valid data loader ids: `allCustomersDl`, ")) { hints.toString() }
        assertEquals("Valid parts of `ordersGrid`: `create`, `ordersMenu`, `ordersMenuItem`.", hints(InvalidEventHandlerRule(), "flowevents")["onOrdersGridMissingAction"])
        assertTrue("onCreateBtnClickReturning" !in hints)
    }

    @Test
    fun `injected fields name the ids of the descriptor and the full class name`() {
        val hints = hints(ScreenControllerInjectsRule(), "flowinjects")

        assertEquals("Valid parts of `customersDataGrid`: `create`, `emptyLabel`, `name`.", hints["missingColumn"])
        assertEquals("The descriptor has no data loaders.", hints["missingDl"])
        assertTrue(hints["autowiredBtn"]!!.startsWith("Did you mean `lazyAutowiredBtn`? Nearest of the 19 component ids: ")) { hints.toString() }
        assertTrue("lazyBtn" !in hints)
        assertEquals(
            "Jmix creates a `io.jmix.flowui.component.grid.DataGridColumn` for the element: declare the field as " +
                "`io.jmix.flowui.component.grid.DataGridColumn` or one of its supertypes.",
            hints(ScreenControllerInjectsRule(), "floweditorcolumn")["wrongEditorColumn"],
        )
        // A nested class as written in source
        assertTrue(hints(ScreenControllerInjectsRule(), "flowtypes")["nameItemButton"]!!.contains("`com.vaadin.flow.component.formlayout.FormLayout.FormItem`"))
    }

    @Test
    fun `the parts of a grid with includeAll are the properties of its entity that exclude doesn't name`() {
        val hints = hints(ScreenControllerInjectsRule(), "flowincludeall")

        // Not `custom`, a column without a property, nor `secret`, which exclude names
        assertEquals("Valid parts of `itemsGrid`: `cost`, `name`, `price`.", hints["itemsMissing"])
        assertEquals("Valid parts of `itemsGrid`: `cost`, `name`, `price`.", hints["itemsCustom"])
        // The entity of a nested container's property, and of a metaClass
        assertEquals("Valid parts of `groupItemsGrid`: `name`, `price`, `secret`.", hints["groupItemsTitle"])
        assertEquals("Valid parts of `metaGrid`: `name`, `price`, `secret`.", hints["metaMissing"])
        assertEquals(
            "Valid parts of `itemsGrid`: `cost`, `name`, `price`.",
            hints(InvalidEventHandlerRule(), "flowincludeall")["onItemsGridMissing"],
        )
    }

    @Test
    fun `controller class annotations name the ids of the descriptor`() {
        val hints = RuleFixtures.run(UiControllerClassAnnotationsRule(), "flowviews").associate { it.target to it.hint }

        assertEquals("Valid component ids: `closeAction`, `saveAction`, `saveBtn`.", hints["io.jmix.lint.fixtures.flowviews.FvMisnamedView@LookupComponent"])
        assertTrue(hints["io.jmix.lint.fixtures.flowviews.FvMisnamedView@EditedEntityContainer"]!!.startsWith("Nearest of the 18 data container ids: "))
    }

    @Test
    fun `property filters name the operations of the property`() {
        val hints = RuleFixtures.run(PropertyFilterOperationRule(), "flowviews").associate { it.message to it.hint }

        assertEquals("Valid operations for `customer.photo`: `IS_SET`.", hints["Non-appropriate operation type \"EQUAL\" for the property \"customer.photo\""])
        assertEquals(
            "Valid operations for `lines`: `IS_COLLECTION_EMPTY`, `MEMBER_OF_COLLECTION`, `NOT_MEMBER_OF_COLLECTION`.",
            hints["Non-appropriate operation type \"EQUAL\" for the property \"lines\""],
        )
    }

    @Test
    fun `created entities and components name the class to inject and the class to create`() {
        val entity = RuleFixtures.run(IncorrectCreateEntityRule(), "createentity").first { it.target!!.endsWith("EntityFactory#entity") }
        val component = RuleFixtures.run(IncorrectCreateUiComponentRule(), "views").first()

        assertTrue(entity.hint!!.startsWith("Inject `io.jmix.core.DataManager` and call `create(io.jmix.lint.fixtures.createentity.CreatedCustomer.class)`"))
        assertEquals(
            "Inject `io.jmix.flowui.UiComponents` and call `create(io.jmix.flowui.kit.component.button.JmixButton.class)` (`::class.java` in Kotlin).",
            component.hint,
        )
    }

    @Test
    fun `missing index columns name the columns of the table, those that contain the name first`() {
        val hints = RuleFixtures.run(IndexOfMissingColumnRule(), "indexmissing").associate { it.message.substringAfter(": ") to it.hint }

        assertTrue(hints["LAT"]!!.startsWith("Nearest of the 11 columns of the table: `DELIVERY_LAT`, ")) { hints.toString() }
        assertEquals("Valid columns of the table: `ID`, `POWER`, `SPEED`.", hints["MACHINE_CODE"])
    }

    @Test
    fun `attributes missing from a fetch plan name the fetch plan to add them to`() {
        val hints = RuleFixtures.run(AttributeNotExistsInFetchPlanRule(), "planattrs").map { it.hint }

        assertTrue("Add `group.code` to the fetch plan `customer-with-group` of the data container `customerDc`." in hints) { hints.toString() }
        assertTrue("Add `orders.total` to the inline `fetchPlan` of the data container `customersDc`." in hints) { hints.toString() }
        // A built-in fetch plan can't be changed
        assertTrue(
            "`_base` is a built-in fetch plan: give the data container `baseCustomersDc` an inline " +
                "`<fetchPlan extends=\"_base\">` with `group.code` instead of the `fetchPlan` attribute." in hints
        ) { hints.toString() }
    }

    @Test
    fun `missing localized messages name the key and the files of the main bundle`() {
        val hints = RuleFixtures.run(DataModelLocalizedMessageMissingRule(), "localization").associate { it.target to it.hint }
        val hint = hints["io.jmix.lint.fixtures.localization.LcOrder"]

        assertTrue(
            hints["io.jmix.lint.fixtures.localization.LcCustomer.email"]!!
                .startsWith("Add the key `io.jmix.lint.fixtures.localization/LcCustomer.email` to ")
        ) { hints.toString() }

        assertEquals(
            "Add the key `io.jmix.lint.fixtures.localization/LcOrder` to " +
                "`src/test/resources/io/jmix/lint/fixtures/localization/messages.properties`, " +
                "`src/test/resources/io/jmix/lint/fixtures/localization/messages_ru.properties`.",
            hint,
        )
    }

    @Test
    fun `datatypes, menu items and views name the existing ones`() {
        fun hints(rule: Rule) =
            RuleFixtures.assertMatchesExpectationsOnClasspath(rule, "cpapp", listOf("cpmodule", "cpweb"), listOf("cplib"), tempDir)
                .associate { it.message to it.hint }

        assertEquals("Valid datatype ids: `ca_percent`, `cpl_money`.", hints(UnknownPropertyDatatypeRule())["Datatype 'ca_unknown' not found"])
        val roles = hints(DesignTimeRoleAbsentScreenRule())
        assertTrue(roles["Menu item ca_nothing does not exist."]!!.startsWith("Nearest of the 30 menu items: ")) { roles.toString() }
        assertTrue(roles["View ca_Missing.list does not exist."]!!.startsWith("Valid view ids: `CaInferredView`, ")) { roles.toString() }
    }

    @Test
    fun `findings whose message says enough have no hint`() {
        val returning = RuleFixtures.run(InvalidEventHandlerRule(), "flowviews").first { it.message == "Event Handler must have void return type" }

        assertNull(returning.hint)
    }

    /** The hints by the method or field name of the target. */
    private fun hints(rule: Rule, fixture: String): Map<String, String> =
        RuleFixtures.run(rule, fixture)
            .filter { it.hint != null }
            .associate { it.target!!.substringAfter('#') to it.hint!! }
}
