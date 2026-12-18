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

import io.jmix.lint.core.Finding
import io.jmix.lint.core.Rule
import io.jmix.lint.core.rules.code.ExperimentalElementUsageRule
import io.jmix.lint.core.rules.code.IncorrectCreateEntityRule
import io.jmix.lint.core.rules.code.InternalElementUsageRule
import io.jmix.lint.core.rules.entity.DeclaringEnumClassRule
import io.jmix.lint.core.rules.entity.DuplicatedVersionAnnotationRule
import io.jmix.lint.core.rules.entity.EntityColumnNameRule
import io.jmix.lint.core.rules.entity.EntityFieldWithoutAnnotationRule
import io.jmix.lint.core.rules.entity.EntityIdMissingRule
import io.jmix.lint.core.rules.entity.FetchEntityAttributeRule
import io.jmix.lint.core.rules.entity.IndexOfMissingColumnRule
import io.jmix.lint.core.rules.entity.InstanceNameRule
import io.jmix.lint.core.rules.entity.LombokDataRule
import io.jmix.lint.core.rules.entity.MandatoryAttributeUnlinkPolicyRule
import io.jmix.lint.core.rules.entity.ReservedEntityAnnotationNameRule
import io.jmix.lint.core.rules.entity.UniqueEntityNameRule
import io.jmix.lint.core.rules.entity.UniqueTableNameRule
import io.jmix.lint.core.rules.entity.UnknownPropertyDatatypeRule
import io.jmix.lint.core.rules.fetchplan.AttributeNotExistsInFetchPlanRule
import io.jmix.lint.core.rules.fetchplan.DuplicateFetchPlanNameRule
import io.jmix.lint.core.rules.menu.DuplicatedMenuItemRule
import io.jmix.lint.core.rules.messages.DataModelLocalizedMessageMissingRule
import io.jmix.lint.core.rules.security.DesignTimeRoleAbsentScreenRule
import io.jmix.lint.core.rules.security.DesignTimeRoleEntityAttributePolicyRule
import io.jmix.lint.core.rules.security.DesignTimeRoleScreenPolicyRule
import io.jmix.lint.core.rules.view.IncorrectCreateUiComponentRule
import io.jmix.lint.core.rules.view.InvalidEventHandlerRule
import io.jmix.lint.core.rules.view.InvalidInstalledDelegateRule
import io.jmix.lint.core.rules.view.PropertyFilterOperationRule
import io.jmix.lint.core.rules.view.ScreenControllerInjectsRule
import io.jmix.lint.core.rules.view.UiControllerClassAnnotationsRule
import io.jmix.lint.core.rules.view.ViewDescriptorRule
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
        assertTrue(roles["Menu item ca_nothing does not exist."]!!.startsWith("Nearest of the 35 menu items: ")) { roles.toString() }
        assertTrue(roles["View ca_Missing.list does not exist."]!!.startsWith("Valid view ids: `CaInferredView`, ")) { roles.toString() }
    }

    @Test
    fun `entities name the other element and the declaration to use`() {
        val versions = targetHints(DuplicatedVersionAnnotationRule(), "version")
        assertEquals("`io.jmix.lint.fixtures.version.TwoVersions#version` has @Version too: keep one of them.", versions["io.jmix.lint.fixtures.version.TwoVersions#secondVersion"])
        assertEquals("`io.jmix.lint.fixtures.version.VersionedBase#version` has @Version too: keep one of them.", versions["io.jmix.lint.fixtures.version.VersionedChild#ownVersion"])

        assertEquals(
            "`caption` has this column too. Give one of them another column, or make it read-only with " +
                "`insertable = false, updatable = false`.",
            targetHints(EntityColumnNameRule(), "columnname")["io.jmix.lint.fixtures.columnname.Document#title"],
        )

        val reserved = targetHints(ReservedEntityAnnotationNameRule(), "reserved")
        assertEquals("Use the prefix that other names of the module have: `IM_ORDER`.", reserved["io.jmix.lint.fixtures.reserved.OrderTable"])
        assertEquals("Use the prefix that other names of the module have: `IM_USER`.", reserved["io.jmix.lint.fixtures.reserved.Customer"])
        assertEquals("Use the prefix that other names of the module have: `im_Select`.", reserved["io.jmix.lint.fixtures.reserved.SelectEntity"])

        val ids = targetHints(EntityIdMissingRule(), "idmissing")
        assertEquals("Declare an id as `io.jmix.lint.fixtures.idmissing.DtoWithJmixId` does: `@JmixId UUID id`.", ids["io.jmix.lint.fixtures.idmissing.DtoWithoutId"])
        // The entity of the same kind nearest to it
        assertEquals(
            "Declare an id as `io.jmix.lint.fixtures.idmissing.OwnIdEntity` does: `@JmixGeneratedValue @Id @Column(name = \"ID\") UUID id`.",
            ids["io.jmix.lint.fixtures.idmissing.NoIdEntity"],
        )

        val fetch = targetHints(FetchEntityAttributeRule(), "fetch")
        assertEquals("Remove `fetch = FetchType.LAZY`.", fetch["io.jmix.lint.fixtures.fetch.FetchOrder#note"])
        assertEquals(
            "Declare `@ManyToOne(fetch = FetchType.LAZY)` and load the reference with a fetch plan that includes it.",
            fetch["io.jmix.lint.fixtures.fetch.FetchOrder#customer"],
        )

        assertTrue(targetHints(LombokDataRule(), "lombok").values.single()!!.startsWith("Use @Getter and @Setter instead."))
        assertTrue(
            targetHints(DeclaringEnumClassRule(), "enumclass")["io.jmix.lint.fixtures.enumclass.EnumOrder#status"]!!
                .startsWith("Declare the field as `String status`, and convert it in the accessors: `OrderStatus getStatus()`")
        )

        val fields = targetHints(EntityFieldWithoutAnnotationRule(), "fieldannotation")
        assertEquals(
            "Add `@Column(name = \"VALIDATED_ONLY\")` to store it, or JPA's `@Transient` if it must not be stored.",
            fields["io.jmix.lint.fixtures.fieldannotation.PlainFieldEntity#validatedOnly"],
        )

        assertTrue(
            targetHints(InstanceNameRule(), "instancename")["io.jmix.lint.fixtures.instancename.NamelessEntity"]!!.endsWith("String attributes: `name`, `code`.")
        )
        assertEquals(
            "Use DeletePolicy.DENY to keep the referenced entity while it is referred to, or DeletePolicy.CASCADE to delete the " +
                "referring ones with it; or make the reference optional.",
            targetHints(MandatoryAttributeUnlinkPolicyRule(), "unlink")["io.jmix.lint.fixtures.unlink.UnlinkOrder#customer"],
        )
    }

    @Test
    fun `entity and table names name the other entity and where it comes from`() {
        fun hints(rule: Rule) =
            RuleFixtures.assertMatchesExpectationsOnClasspath(rule, "cpapp", listOf("cpmodule", "cpweb"), listOf("cplib"), tempDir)
                .associate { it.target to it.hint }

        val names = hints(UniqueEntityNameRule())
        assertEquals("`io.jmix.lint.fixtures.cpapp.CaKtProduct` has the name `cpl_Product` too.", names["io.jmix.lint.fixtures.cpapp.CaProduct@JmixEntity:cpl_Product"])
        assertTrue(names["io.jmix.lint.fixtures.cpapp.CaOrder@Entity:cpm_Order"]!!.startsWith("`io.jmix.lint.fixtures.cpmodule.CmOrder` (module `")) { names.toString() }
        val tables = hints(UniqueTableNameRule())
        assertEquals(
            "`io.jmix.lint.fixtures.cplib.ClProduct` (`library.jar`) is mapped to the table `CPL_PRODUCT` too.",
            tables["io.jmix.lint.fixtures.cpapp.CaProduct@Table"],
        )
        // The other entity's spelling of the table
        assertEquals(
            "`io.jmix.lint.fixtures.cpapp.CaKtProduct` is mapped to the table `CPM_ORDER` too.",
            tables["io.jmix.lint.fixtures.cpapp.CaLowerOrder@Table"],
        )
    }

    @Test
    fun `configuration files name the other element`() {
        val fetchPlans = targetHints(DuplicateFetchPlanNameRule(), "fetchplans")
        assertEquals(
            "Jmix ignores this one and uses the fetch plan at line 3: merge them, or rename this one.",
            fetchPlans["io/jmix/lint/fixtures/fetchplans/fetch-plans.xml#customer-full@13"],
        )
        assertEquals("Jmix uses this one and ignores the fetch plan at line 13.", fetchPlans["io/jmix/lint/fixtures/fetchplans/fetch-plans.xml#customer-full@3"])

        val menu = RuleFixtures.run(DuplicatedMenuItemRule(), "menu").map { it.hint }
        assertTrue("Also at line 8. An item's id is its `id`, else its `view`, else `bean#beanMethod`." in menu) { menu.toString() }
        assertTrue("Jmix merges it with the menu at line 40: declare its items in one of them." in menu) { menu.toString() }
    }

    @Test
    fun `roles and API usages name what to change`() {
        assertEquals(
            "Add `\"rl_Order.list\"` to `viewIds` of @ViewPolicy, or the menu item is hidden from users of the role.",
            targetHints(DesignTimeRoleScreenPolicyRule(), "roles")["io.jmix.lint.fixtures.roles.MenuRole@menu:rl_orders"],
        )
        assertEquals(
            "MODIFY includes VIEW: remove `name` from the VIEW policy.",
            targetHints(DesignTimeRoleEntityAttributePolicyRule(), "roles")["io.jmix.lint.fixtures.roles.SalesRole@io.jmix.lint.fixtures.roles.RoleCustomer.name"],
        )

        val internal = targetHints(InternalElementUsageRule(frameworkPackage = "io.jmix.core"), "apiusage")
        assertEquals("`io.jmix.lint.fixtures.apiusage.api.InternalMarker` is marked @Internal.", internal["io.jmix.lint.fixtures.apiusage.Usages@class:io.jmix.lint.fixtures.apiusage.api.InternalMarker"])
        assertEquals(
            "`io.jmix.lint.fixtures.apiusage.impl.ImplHelper` is in the package `io.jmix.lint.fixtures.apiusage.impl`, which is marked @Internal.",
            internal["io.jmix.lint.fixtures.apiusage.Usages@helper:io.jmix.lint.fixtures.apiusage.impl.ImplHelper"],
        )
        assertEquals(
            "`io.jmix.lint.fixtures.apiusage.api.ExperimentalService` is marked @Experimental.",
            targetHints(ExperimentalElementUsageRule(frameworkPackage = "io.jmix.core"), "apiusage")["io.jmix.lint.fixtures.apiusage.Usages@experimental:io.jmix.lint.fixtures.apiusage.api.ExperimentalService"],
        )
    }

    @Test
    fun `views name the events of the target, the other element and the fetch plan to change`() {
        assertEquals(
            "Valid events of `io.jmix.flowui.kit.component.button.JmixButton`: `com.vaadin.flow.component.ClickEvent`.",
            hints(InvalidEventHandlerRule(), "flowevents")["onUpdateStockButtonClickWrong"],
        )

        val descriptors = targetHints(ViewDescriptorRule(), "flowviews")
        fun at(element: String) = descriptors["io/jmix/lint/fixtures/flowviews/$element"]
        assertEquals("`<collection>` at line 4 has this id too.", at("fv-order-list-view.xml#ordersDc@12"))
        assertTrue(at("fv-components-view.xml#genericFilter@34")!!.startsWith("Nearest of the 36 component ids: `nameFilter`, ")) { descriptors.toString() }
        assertEquals("Add `customer` to the inline `fetchPlan` of the data container `orderDc`.", at("fv-order-detail-view.xml#customerDc@12"))
        assertEquals("`_base` is a built-in fetch plan: give the data container `namedOrderDc` an inline `<fetchPlan extends=\"_base\">` with `lines` instead of the `fetchPlan` attribute.", at("fv-order-detail-view.xml#namedLinesDc@35"))
        assertEquals("Give the data container `unplannedOrderDc` a fetch plan that includes `lines`.", at("fv-order-detail-view.xml#unplannedLinesDc@16"))
        assertEquals(
            "`<button>` in the descriptor this one extends has this id too.",
            targetHints(ViewDescriptorRule(), "viewextends")["io/jmix/lint/fixtures/viewextends/ve-merge-view.xml#firstBtn@31"],
        )
    }

    @Test
    fun `findings whose message says enough have no hint`() {
        val returning = RuleFixtures.run(InvalidEventHandlerRule(), "flowviews").first { it.message == "Event Handler must have void return type" }

        assertNull(returning.hint)
    }

    /** The hints by the target. */
    private fun targetHints(rule: Rule, fixture: String): Map<String?, String?> =
        RuleFixtures.run(rule, fixture).associate { it.target to it.hint }

    /** The hints by the method or field name of the target. */
    private fun hints(rule: Rule, fixture: String): Map<String, String> =
        RuleFixtures.run(rule, fixture)
            .filter { it.hint != null }
            .associate { it.target!!.substringAfter('#') to it.hint!! }
}
