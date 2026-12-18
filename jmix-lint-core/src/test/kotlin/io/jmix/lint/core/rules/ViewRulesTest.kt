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
import io.jmix.lint.core.rules.view.DataLoadInGridColumnRendererRule
import io.jmix.lint.core.rules.view.IncorrectCreateUiComponentRule
import io.jmix.lint.core.rules.view.InvalidEventHandlerRule
import io.jmix.lint.core.rules.view.InvalidInstalledDelegateRule
import io.jmix.lint.core.rules.view.PropertyFilterOperationRule
import io.jmix.lint.core.rules.view.ProvidedAttributeRule
import io.jmix.lint.core.rules.view.ScreenControllerInjectsRule
import io.jmix.lint.core.rules.view.ThemeUtilityClassesRule
import io.jmix.lint.core.rules.view.TooManyComponentRenderersRule
import io.jmix.lint.core.rules.view.TransactionalAnnotationUsageRule
import io.jmix.lint.core.rules.view.UiControllerClassAnnotationsRule
import io.jmix.lint.core.rules.view.ViewControllerRule
import io.jmix.lint.core.rules.view.ViewDescriptorRule
import javassist.ClassPool
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ViewRulesTest {

    @Test
    fun `transactional in views and fragments`() {
        assertMatchesExpectations(TransactionalAnnotationUsageRule(), "views")
    }

    @Test
    fun `duplicated route`() {
        val messages = assertMatchesExpectations(ViewControllerRule(), "views")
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
        // Jmix 2.3 and later: "Host data holder is null"
        assertEquals(setOf(Severity.ERROR), findings.map { it.severity }.toSet())
        assertEquals(setOf(null), findings.map { it.hint }.toSet())
    }

    @Test
    fun `provided attribute before Jmix 2_3, an info`(@TempDir dir: Path) {
        // Jmix 2.2 has no fragments and doesn't read the attribute
        val classes = RuleFixtures.copyClassesWithout(setOf("io.jmix.flowui.xml.layout.support.DataComponentsLoaderSupport"), dir)

        val findings = RuleFixtures.run(ProvidedAttributeRule(), "flowviews", classes)

        assertEquals(RuleFixtures.run(ProvidedAttributeRule(), "flowviews").map { it.target }, findings.map { it.target })
        assertEquals(setOf(Severity.INFO), findings.map { it.severity }.toSet())
        assertEquals(setOf("This Jmix doesn't read `provided`: Jmix 2.3 added it, with fragments."), findings.map { it.hint }.toSet())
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
    fun `event types of the targets`() {
        val messages = assertMatchesExpectations(InvalidEventHandlerRule(), "flowevents")
            .associate { it.target!!.substringAfter('#') to it.message.removePrefix("Event Handler must have single argument with type that extends ") }

        assertEquals(
            mapOf(
                "onUpdateStockButtonClickWrong" to "com.vaadin.flow.component.ClickEvent",
                "onFragmentEventWrong" to "io.jmix.lint.fixtures.flowevents.FeFragment.MyEvent",
                "onNameFieldClick" to "com.vaadin.flow.component.AbstractField.ComponentValueChangeEvent",
                "onDetailsToggleWrong" to "com.vaadin.flow.component.details.Details.OpenedChangeEvent",
                "onDetailsAny" to "com.vaadin.flow.component.details.Details.OpenedChangeEvent",
                "onOrdersDcClick" to "io.jmix.flowui.model.CollectionContainer.CollectionChangeEvent",
                "onOrdersGridCreateClick" to "io.jmix.flowui.kit.action.ActionPerformedEvent",
                "onOrdersGridMissingAction" to "Unable to find specified ui component",
            ),
            messages,
        )
    }

    @Test
    fun `property filter operations`() {
        val messages = assertMatchesExpectations(PropertyFilterOperationRule(), "flowviews").map { it.message }

        assertTrue("Non-appropriate operation type \"GREATER\" for the property \"customer.active\"" in messages) { messages.toString() }
        assertTrue("Non-appropriate operation type \"EQUAL\" for the property \"customer.photo\"" in messages) { messages.toString() }
    }

    @Test
    fun `property filter operations before Jmix 2_3`(@TempDir dir: Path) {
        // Jmix 2.2: no IN_LIST, NOT_IN_LIST, IN_INTERVAL and DATE_EQUALS, no FileRef operations of their own, and no
        // check of the operation in PropertyFilter
        val packages = listOf("io.jmix.flowui.component.propertyfilter", "io.jmix.lint.fixtures.flowviews")
        RuleFixtures.copyClasses(packages, dir, removedFields = setOf("IN_LIST", "NOT_IN_LIST", "IN_INTERVAL", "DATE_EQUALS"))
        RuleFixtures.writeEmptyClass("io.jmix.flowui.component.propertyfilter.PropertyFilter", dir)
        RuleFixtures.writeEmptyClass("io.jmix.flowui.component.propertyfilter.PropertyFilterSupport", dir)

        val findings = RuleFixtures.run(PropertyFilterOperationRule(), "flowviews", listOf(dir))
            .associate { it.message.removePrefix("Non-appropriate operation type ") to (it.severity to it.hint) }

        // Not constants of the enum: Jmix fails to load them
        val missing = listOf(
            "\"DATE_EQUALS\" for the property \"customer.birthDate\"", "\"IN_INTERVAL\" for the property \"customer.callTime\"",
            "\"IN_LIST\" for the property \"customer.callTime\"", "\"IN_LIST\" for the property \"customer\"",
            "\"LIKE\" for the property \"number\"",
        )
        // Constants the property doesn't have: Jmix 2.x doesn't check them, in a generic filter neither
        val unavailable = listOf(
            "\"GREATER\" for the property \"number\"", "\"GREATER\" for the property \"customer.active\"",
            "\"CONTAINS\" for the property \"customer.status\"", "\"IS_COLLECTION_EMPTY\" for the property \"customer\"",
            "\"EQUAL\" for the property \"lines\"", "\"LESS\" for the property \"number\"",
        )
        assertEquals((missing.map { it to Severity.ERROR } + unavailable.map { it to Severity.WARNING }).toMap(), findings.mapValues { it.value.first })
        assertEquals(
            "This Jmix has no operation `IN_LIST`. Valid operations for `customer`: `EQUAL`, `IS_SET`, `NOT_EQUAL`.",
            findings.getValue("\"IN_LIST\" for the property \"customer\"").second,
        )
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
    fun `children the component library allows`() {
        val messages = assertMatchesExpectations(ViewDescriptorRule(), "flowstructure").map { it.message }

        assertEquals(
            listOf(
                "<sidePanelLayout> can not have more than 2 sub tag(s)",
                "<sidePanelLayout> can not have more than 2 sub tag(s)",
                "<chartButton> can not have more than 0 sub tag(s)",
                "<footer> can not have more than 0 sub tag(s)",
                "<footer> can not have more than 0 sub tag(s)",
                "<scroller> can not have more than 1 child tag of class com.vaadin.flow.component.Component",
                "<urlQueryParameters> can not be child of <scroller>",
                "<urlQueryParameters> can not be child of <scroller>",
                "<html> can not have more than 1 <content>",
                "<html> can not have more than 1 <content>",
                "<propertyFilter> can not have more than 1 <note>",
                "<toolbar> can not have more than 1 child tag of class com.vaadin.flow.component.html.Span",
                "<nativeLabel> can not have sub tags",
                "<propertyFilter> can not have more than 1 child tags",
                "<section> can not have more than 1 <tooltip>",
                "<prefix> can not have more than 1 <slot>",
                "<prefix> can not have more than 1 <slot>",
                "<section> can not have more than 1 <c:chartButton>",
                "<icon> tag should have exactly one subtag",
                "<uploadIcon> tag should have exactly one subtag",
                "<toolbar> can not have more than 2 child tags of class io.jmix.flowui.kit.component.button.JmixButton",
                "<toolbar> can not have more than 2 child tags of class io.jmix.flowui.kit.component.button.JmixButton",
                "<vbox> can not be child of <toolbar>",
                "<dataGrid> can not have more than 1 <columns>",
                "<dataGrid> can not have more than 1 <actions>",
                "<columns> can not have more than 1 <editorActionsColumn>",
                "<hub> can not have more than 1 <pin>",
            ).sorted(),
            messages.sorted(),
        )
    }

    @Test
    fun `children by a kit that can't turn a check off`(@TempDir oldKitDir: Path) {
        // Jmix 2.5's kit: its annotations have no enableInspection, so the entries that allow no tag are left out
        RuleFixtures.copyClasses(listOf("io.jmix.flowui.kit.meta"), oldKitDir, removedMethod = "enableInspection")

        // listOf: a Path is an Iterable of its name elements; the last directory is searched first
        val messages = RuleFixtures.run(ViewDescriptorRule(), "flowstructure", RuleFixtures.classesDirs + listOf(oldKitDir))
            .map { it.message }

        assertFalse("<nativeLabel> can not have sub tags" in messages)
        assertTrue("<propertyFilter> can not have more than 1 child tags" in messages)
        assertTrue("<html> can not have more than 1 <content>" in messages)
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

    @Test
    fun `components in a lazy tab before Jmix 2_3, infos`(@TempDir dir: Path) {
        // Jmix 2.2 loads every tab with the view
        val classes = RuleFixtures.copyClassesWithout(setOf("io.jmix.flowui.xml.layout.loader.container.TabSheetLoader\$LazyTabLoader"), dir)
        val hint = "This Jmix loads every tab with the view: `lazy` takes effect since Jmix 2.3."

        fun severities(rule: io.jmix.lint.core.Rule, fixture: String, classesDirs: List<Path> = RuleFixtures.classesDirs) =
            RuleFixtures.run(rule, fixture, classesDirs).associate { it.target to (it.severity to it.hint) }

        val handlers = severities(InvalidEventHandlerRule(), "flowviews")
        val oldHandlers = severities(InvalidEventHandlerRule(), "flowviews", classes)
        val lazyHandler = "io.jmix.lint.fixtures.flowviews.FvOrderListView#onLazyBtnClick"
        assertEquals(Severity.ERROR to null, handlers[lazyHandler])
        assertEquals(handlers + (lazyHandler to (Severity.INFO to hint)), oldHandlers)

        val injects = severities(ScreenControllerInjectsRule(), "flowinjects")
        val oldInjects = severities(ScreenControllerInjectsRule(), "flowinjects", classes)
        val lazyFields = listOf("lazyBtn", "plainLazyBtn", "lazyAutowiredBtn").map { "io.jmix.lint.fixtures.flowinjects.FiInjectsView#$it" }
        assertEquals(lazyFields.map { Severity.ERROR to null }, lazyFields.map { injects[it] })
        assertEquals(injects + lazyFields.associateWith { Severity.INFO to hint }, oldInjects)
    }

    @Test
    fun `injected components missing from the descriptor or in a lazy tab`() {
        val messages = assertMatchesExpectations(ScreenControllerInjectsRule(), "flowinjects").associate { it.target to it.message }

        assertEquals("Component cannot be found in view descriptor", messages["io.jmix.lint.fixtures.flowinjects.FiInjectsView#missingBtn"])
        assertEquals("Component cannot be found in view descriptor", messages["io.jmix.lint.fixtures.flowinjects.FiInjectsView#missingColumn"])
        assertEquals("Component cannot be found in view descriptor", messages["io.jmix.lint.fixtures.flowinjects.FiInjectsView#gridMissingAction"])
        assertEquals(
            "Component cannot be injected because it is located inside of lazy tab \"tabSheet.lazyTab\"",
            messages["io.jmix.lint.fixtures.flowinjects.FiInjectsView#lazyBtn"],
        )
        assertEquals(
            "Component cannot be injected because it is located inside of lazy tab \"plainLazyTab\"",
            messages["io.jmix.lint.fixtures.flowinjects.FiInjectsView#plainLazyBtn"],
        )
        assertEquals(
            "MessageBundle should be injected with @io.jmix.flowui.view.ViewComponent",
            messages["io.jmix.lint.fixtures.flowinjects.FiInjectsView#autowiredMessages"],
        )
    }

    @Test
    fun `columns of grids with includeAll`() {
        assertMatchesExpectations(ScreenControllerInjectsRule(), "flowincludeall")
        assertMatchesExpectations(InvalidEventHandlerRule(), "flowincludeall")
        assertMatchesExpectations(InvalidInstalledDelegateRule(), "flowincludeall")
    }

    @Test
    fun `the editorActionsColumn of a grid is a DataGridColumn`() {
        val messages = assertMatchesExpectations(ScreenControllerInjectsRule(), "floweditorcolumn").map { it.message }
        assertEquals(listOf("Injected type is incorrect (should be DataGridColumn)"), messages)
        val handlerMessages = assertMatchesExpectations(InvalidEventHandlerRule(), "floweditorcolumn").map { it.message }
        assertTrue(handlerMessages.single().endsWith("DataGridColumnVisibilityChangedEvent")) { handlerMessages.toString() }
        assertTrue(RuleFixtures.run(InvalidInstalledDelegateRule(), "floweditorcolumn").isEmpty())
    }

    @Test
    fun `injected types and fragment content types by the UI kits`() {
        val messages = assertMatchesExpectations(ScreenControllerInjectsRule(), "flowtypes").associate { it.target to it.message }
        val view = "io.jmix.lint.fixtures.flowtypes.TtTypesView#"

        assertEquals(
            mapOf(
                "saveBtn" to "JmixButton",
                "chartBtn" to "JmixButton",
                "orderDl" to "InstanceLoader",
                "ordersInstanceLoader" to "CollectionLoader",
                "orderDc" to "InstanceContainer",
                "closeAction" to "AppCloseAction",
                "standardCloseAction" to "AppCloseAction",
                "exportAction" to "ExportAction",
                "reportAction" to "ReportAction",
                "gridCreate" to "AppCreateAction",
                "numberColumnButton" to "DataGridColumn",
                "lazyField" to "TypedTextField",
                "itemField" to "TypedTextField",
                "nameItemButton" to "FormItem",
                "otherFragment" to "TtAddressFragment",
            ).map { (field, type) -> view + field to "Injected type is incorrect (should be $type)" }.toMap(),
            messages,
        )

        val fragments = assertMatchesExpectations(ViewControllerRule(), "flowtypes")
        assertEquals(
            listOf("Fragment content type (HorizontalLayout) and XML content type (vbox : VerticalLayout) don't match"),
            fragments.map { it.message },
        )
    }

    @Test
    fun `message bundle injected with ViewComponent before Jmix 2_3, an info`(@TempDir oldJmixDir: Path) {
        RuleFixtures.copyClasses(listOf("io.jmix.flowui.view", "io.jmix.lint.fixtures.flowinjects"), oldJmixDir)
        // Before Jmix 2.3 the injector of view elements doesn't create message bundles: the view's injector of the
        // time gives one to an @Autowired field and to a @ViewComponent one. Studio expects @Autowired.
        RuleFixtures.writeEmptyClass("io.jmix.flowui.sys.autowire.ViewElementsDependencyInjector", oldJmixDir)

        val messages = RuleFixtures.run(ScreenControllerInjectsRule(), "flowinjects", listOf(oldJmixDir))
            .filter { it.message.startsWith("MessageBundle") }

        assertEquals(
            listOf(
                "io.jmix.lint.fixtures.flowinjects.FiInjectsView#messageBundle: " +
                    "MessageBundle should be injected with @org.springframework.beans.factory.annotation.Autowired: INFO",
            ),
            messages.map { "${it.target}: ${it.message}: ${it.severity}" },
        )
        assertTrue(messages.single().hint!!.contains("either annotation")) { messages.single().hint }
    }

    @Test
    fun `message bundle injected with Autowired, an info until Jmix 3_0 and an error since`(@TempDir jmix2Dir: Path) {
        fun bundles(classesDirs: List<Path>) = RuleFixtures.run(ScreenControllerInjectsRule(), "flowinjects", classesDirs)
            .filter { it.message.startsWith("MessageBundle") }
            .associate { it.target to (it.severity to it.hint) }
        val field = "io.jmix.lint.fixtures.flowinjects.FiInjectsView#autowiredMessages"

        // Since 3.0 Jmix gives only a @ViewComponent field a message bundle
        val (latest, latestHint) = bundles(RuleFixtures.classesDirs).getValue(field)
        assertEquals(Severity.ERROR, latest)
        assertTrue(latestHint!!.contains("throws \"messageGroup is not set\"")) { latestHint }

        // Until 3.0 its ReflectionCacheManager collects @Autowired fields too, for the message bundle
        RuleFixtures.copyClasses(listOf("io.jmix.flowui.view", "io.jmix.flowui.sys.autowire", "io.jmix.lint.fixtures.flowinjects"), jmix2Dir)
        val manager = ClassPool(true).makeClass("io.jmix.flowui.sys.autowire.ReflectionCacheManager")
        manager.classFile.constPool.addClassInfo("org.springframework.beans.factory.annotation.Autowired")
        manager.writeFile(jmix2Dir.toString())

        val (jmix2, jmix2Hint) = bundles(listOf(jmix2Dir)).getValue(field)
        assertEquals(Severity.INFO, jmix2)
        assertTrue(jmix2Hint!!.contains("Jmix 3.0 no longer does")) { jmix2Hint }
    }

    @Test
    fun `installed delegates outside controllers or with a missing target`() {
        val messages = assertMatchesExpectations(InvalidInstalledDelegateRule(), "flowinjects")
            .groupBy({ it.target }, { it.message })

        assertEquals(
            listOf("Delegate can be installed only inside UI controller", "Unable to find installation point for delegate"),
            messages["io.jmix.lint.fixtures.flowinjects.FiPlainBean#labelGenerator"],
        )
        assertEquals(
            listOf("Unable to find installation point for delegate", "Unable to find specified ui component"),
            messages["io.jmix.lint.fixtures.flowinjects.FiInjectsView#missingGridTooltipGenerator"],
        )
        assertEquals(
            listOf("Unable to find installation point for delegate"),
            messages["io.jmix.lint.fixtures.flowinjects.FiInjectsView#customersDcItemPropertyChange"],
        )
    }

    @Test
    fun `installation points and parameter types of installed delegates`() {
        val messages = assertMatchesExpectations(InvalidInstalledDelegateRule(), "flowinstalls")
            .groupBy({ it.target!!.substringAfter('#') }, { it.message })
            .mapValues { it.value.joinToString("; ") }

        assertEquals(
            mapOf(
                "wrongLabelGenerator" to "Install handler must accept parameters: (com.vaadin.flow.component.button.Button)",
                "unknownGenerator" to UNKNOWN_INSTALL_POINT,
                "ordersGridTooltipGeneratorTwice" to "Install handler must accept parameters: (java.lang.Object)",
                "detailsSummaryGenerator" to "Installation point must be a method with void return type and single, FunctionalInterface type parameter",
                "ordersDlWrongLoadDelegate" to "Install handler must accept parameters: (io.jmix.core.LoadContext)",
                "unknownDelegate" to UNKNOWN_INSTALL_POINT,
                "ordersGridCreateAfterSaveHandlerTwice" to "Install handler must accept parameters: (java.lang.Object)",
                "ordersGridMissingPartSaveHandler" to UNKNOWN_INSTALL_POINT,
                "ordersGridNumberTooltipGeneratorTwice" to "Install handler must accept parameters: (java.lang.Object)",
                "ordersGridNumberUnknownGenerator" to UNKNOWN_INSTALL_POINT,
                "ordersGridCustomerNameUnknownGenerator" to UNKNOWN_INSTALL_POINT,
                "ordersGridTotalUnknownGenerator" to UNKNOWN_INSTALL_POINT,
                "theFragmentChangeHandlerWrong" to "Install handler must accept parameters: (java.lang.String)",
                "nameFieldValidatorTwice" to "Install handler must accept parameters: (java.lang.Object)",
                "passwordFieldValidatorWrong" to "Install handler must accept parameters: (java.lang.String)",
                "passwordFieldValidatorTwice" to "Install handler must accept parameters: (java.lang.String)",
                "ordersGridMissingColumnTooltipGenerator" to "$UNKNOWN_INSTALL_POINT; Unable to find specified ui component",
                "ordersGridCustomerMissingTooltipGenerator" to "$UNKNOWN_INSTALL_POINT; Unable to find specified ui component",
            ),
            messages,
        )
    }

    @Test
    fun `ids of the descriptors a view descriptor extends`() {
        val rules = listOf(
            InvalidEventHandlerRule(),
            ScreenControllerInjectsRule(),
            InvalidInstalledDelegateRule(),
            UiControllerClassAnnotationsRule(),
            ViewDescriptorRule(),
            PropertyFilterOperationRule(),
            TooManyComponentRenderersRule(),
            AttributeNotExistsInFetchPlanRule(),
        )
        rules.forEach { assertMatchesExpectations(it, "viewextends") }
    }

    @Test
    fun `descriptor that extends one of a jar`(@TempDir dir: Path) {
        val library = dir.resolve("library.jar")
        ZipOutputStream(Files.newOutputStream(library)).use { zip ->
            zip.putNextEntry(ZipEntry("io/jmix/lint/fixtures/viewextends/lib/ve-lib-base-view.xml"))
            zip.write(
                """
                <view xmlns="http://jmix.io/schema/flowui/view" title="Library base">
                    <layout>
                        <button id="libBtn"/>
                    </layout>
                </view>
                """.trimIndent().toByteArray(),
            )
            zip.closeEntry()
        }
        val missing = "io.jmix.lint.fixtures.viewextends.VeLibExtView#missingLibBtn"

        // Without the jar the descriptor it extends isn't found, and nothing is known to be missing
        val withoutLibrary = RuleFixtures.run(ScreenControllerInjectsRule(), "viewextends").map { it.target }
        val withLibrary = RuleFixtures.run(ScreenControllerInjectsRule(), "viewextends", libraries = listOf(library)).map { it.target }

        assertTrue(withoutLibrary.none { it?.contains("VeLibExtView") == true }) { withoutLibrary.toString() }
        assertEquals((withoutLibrary + missing).sortedBy { it }, withLibrary.sortedBy { it })
    }

    private companion object {
        const val UNKNOWN_INSTALL_POINT = "Unable to find installation point for delegate"
    }
}
