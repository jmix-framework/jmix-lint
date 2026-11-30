package io.jmix.lint.core.rules

import io.jmix.lint.core.rules.RuleFixtures.assertMatchesExpectations
import io.jmix.lint.core.rules.view.DataLoadInGridColumnRendererRule
import io.jmix.lint.core.rules.view.IncorrectCreateUiComponentRule
import io.jmix.lint.core.rules.view.InvalidEventHandlerRule
import io.jmix.lint.core.rules.view.PropertyFilterOperationRule
import io.jmix.lint.core.rules.view.ProvidedAttributeRule
import io.jmix.lint.core.rules.view.ThemeUtilityClassesRule
import io.jmix.lint.core.rules.view.TooManyComponentRenderersRule
import io.jmix.lint.core.rules.view.TransactionalAnnotationUsageRule
import io.jmix.lint.core.rules.view.UiControllerClassAnnotationsRule
import io.jmix.lint.core.rules.view.ViewControllerRouteRule
import io.jmix.lint.core.rules.view.ViewDescriptorRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class ViewRulesTest {

    @Test
    fun `transactional in views and fragments`() {
        assertMatchesExpectations(TransactionalAnnotationUsageRule(), "views")
    }

    @Test
    fun `duplicated route`() {
        val messages = assertMatchesExpectations(ViewControllerRouteRule(), "views")
            .associate { it.target to it.message }

        assertEquals(
            "Duplicated @Route value \"orders\". See io.jmix.lint.fixtures.views.OrderListView",
            messages["io.jmix.lint.fixtures.views.OrderCopyView"],
        )
    }

    @Test
    fun `UI component created with its constructor`() {
        assertMatchesExpectations(IncorrectCreateUiComponentRule(), "views")
    }

    @Test
    fun `non-constant field in theme utility classes`() {
        assertMatchesExpectations(ThemeUtilityClassesRule(), "views")
    }

    @Test
    fun `provided attribute outside fragments`() {
        val findings = assertMatchesExpectations(ProvidedAttributeRule(), "flowviews")
        assertEquals(setOf("Attribute 'provided' makes sense for Fragments only"), findings.map { it.message }.toSet())
    }

    @Test
    fun `controller class annotations`() {
        val messages = assertMatchesExpectations(UiControllerClassAnnotationsRule(), "flowviews").map { it.message }.toSet()

        assertEquals(
            setOf(
                "Unable to find specified data container",
                "Unable to find specified component",
                "This annotation can be used only in Jmix UI controllers",
            ),
            messages,
        )
    }

    @Test
    fun `invalid event handlers`() {
        val messages = assertMatchesExpectations(InvalidEventHandlerRule(), "flowviews")
            .associate { it.target to it.message }

        assertEquals("Unable to find specified ui component", messages["io.jmix.lint.fixtures.flowviews.FvOrderListView#onMissingBtnClick"])
        assertEquals("Handlers for component inside lazy tab are not available", messages["io.jmix.lint.fixtures.flowviews.FvOrderListView#onLazyBtnClick"])
        assertEquals("Event Handler must have void return type", messages["io.jmix.lint.fixtures.flowviews.FvOrderListView#onCreateBtnClickReturning"])
        assertEquals(
            "Event Handler must have single argument with type that extends java.util.EventObject",
            messages["io.jmix.lint.fixtures.flowviews.FvOrderListView#onCreateBtnAbstractEvent"],
        )
        assertEquals("Event Handler must be located only inside UI controller", messages["io.jmix.lint.fixtures.flowviews.FvPlainService#onButtonClick"])
    }

    @Test
    fun `property filter operations`() {
        val messages = assertMatchesExpectations(PropertyFilterOperationRule(), "flowviews").map { it.message }

        assertTrue("Non-appropriate operation type \"GREATER\" for the property \"customer.active\"" in messages) { messages.toString() }
        assertTrue("Non-appropriate operation type \"EQUAL\" for the property \"customer.photo\"" in messages) { messages.toString() }
    }

    @Test
    fun `property filter operations before Jmix 2_7`(@TempDir currentJmixDir: Path, @TempDir oldJmixDir: Path) {
        val packages = listOf("io.jmix.flowui.component.propertyfilter", "io.jmix.lint.fixtures.flowviews")
        RuleFixtures.copyClasses(packages, currentJmixDir)
        // No DATE_EQUALS before Jmix 2.7.0, no FileRef operations of their own before 2.7.5
        RuleFixtures.copyClasses(packages, oldJmixDir, removedField = "DATE_EQUALS")
        RuleFixtures.writeEmptyClass("io.jmix.flowui.component.propertyfilter.PropertyFilterSupport", oldJmixDir)

        val current = RuleFixtures.run(PropertyFilterOperationRule(), "flowviews", listOf(currentJmixDir)).map { it.message }.toSet()
        val old = RuleFixtures.run(PropertyFilterOperationRule(), "flowviews", listOf(oldJmixDir)).map { it.message }.toSet()

        val dateEquals = "Non-appropriate operation type \"DATE_EQUALS\" for the property \"customer.birthDate\""
        val fileRefEqual = "Non-appropriate operation type \"EQUAL\" for the property \"customer.photo\""
        assertEquals(RuleFixtures.run(PropertyFilterOperationRule(), "flowviews").map { it.message }.toSet(), current)
        assertEquals(current - fileRefEqual + dateEquals, old)
    }

    @Test
    fun `view descriptor semantics`() {
        val messages = assertMatchesExpectations(ViewDescriptorRule(), "flowviews").map { it.message }.toSet()

        assertEquals(
            setOf(
                "Duplicate id \"ordersDc\"",
                "Duplicate id \"urlParams\"",
                "Duplicate id \"refreshAction\"",
                "Duplicate id \"createBtn\"",
                "Duplicate id \"create\"",
                "Duplicate id \"secondTab\"",
                "Duplicate id \"ordersDataGrid\"",
                "\"wrong-id\" is not valid Java identifier",
                "\"class\" is not valid Java identifier",
                "Empty collection loader will load all instances of the entity, which may affect performance",
                "Query in itemsQuery must contain the :searchString parameter",
                "Nested data container declared without fetch plan",
                "Nested data container references property \"lines.order\", but the property is not included in the fetch plan",
                "Nested data container references property \"customer\", but the property is not included in the fetch plan",
                "Nested data container references property \"lines.order.customer\", but the property is not included in the fetch plan",
                "Nested data container references property \"lines\", but the property is not included in the fetch plan",
                "Detail action can be placed only inside detail view",
                "Duplicated attribute \"name = customer\"",
                "Duplicated attribute \"name = product\"",
                "Duplicated column with id \"number\"",
                "Duplicated column with id \"total\"",
                "The corresponding data loader is read-only. Your changes will not be automatically saved on saving the DataContext",
                "Values outside the range [1, 6] can cause accessibility issues",
                "Title and Subtitle attributes will be ignored when related elements are present",
                "Title and Subtitle elements and attributes will be ignored when Header element is present",
                "emptyStateComponent can not contain more than 1 component",
                "tab can not contain more than 2 components (and one of them can only be a tooltip)",
                "Fragment content can not have more than one child tag",
                "Referenced component should be <simplePagination>",
                "Component with id \"missingFilter\" not found",
                "A \"boardRow\" element cannot have more than 4 nested elements",
                "Duplicate id \"first\"",
                "Duplicate id \"byNumber\"",
                "Duplicate id \"tiles\"",
                "labelsPosition=\"ASIDE\" property has effect only for <formItem> child",
                "maxColumns only works when the autoResponsive attribute is true",
            ),
            messages,
        )
    }

    @Test
    fun `too many component renderers in a grid`() {
        val messages = assertMatchesExpectations(TooManyComponentRenderersRule(), "grids").map { it.message }.toSet()

        assertEquals(
            setOf(
                "Grid 'ordersGrid' has 4 ComponentRenderers (more than 3). ComponentRenderer renders a full component " +
                    "per cell; prefer LitRenderer or TextRenderer for simple cells.",
                "Grid 'customersGrid' has 4 ComponentRenderers (more than 3). ComponentRenderer renders a full " +
                    "component per cell; prefer LitRenderer or TextRenderer for simple cells.",
                "Grid 'captured' has 4 ComponentRenderers (more than 3). ComponentRenderer renders a full " +
                    "component per cell; prefer LitRenderer or TextRenderer for simple cells.",
                "Grid 'reportGrid' has 4 ComponentRenderers (more than 3). ComponentRenderer renders a full " +
                    "component per cell; prefer LitRenderer or TextRenderer for simple cells.",
            ),
            messages,
        )
    }

    @Test
    fun `data load in a grid column renderer`() {
        assertMatchesExpectations(DataLoadInGridColumnRendererRule(), "grids")
    }
}
