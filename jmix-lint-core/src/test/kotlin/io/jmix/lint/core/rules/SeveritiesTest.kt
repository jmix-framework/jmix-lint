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

import io.jmix.lint.core.BuiltInRules
import io.jmix.lint.core.Rule
import io.jmix.lint.core.Severity
import io.jmix.lint.core.Severity.ERROR
import io.jmix.lint.core.Severity.INFO
import io.jmix.lint.core.Severity.WARNING
import io.jmix.lint.core.rules.entity.EntityColumnNameRule
import io.jmix.lint.core.rules.entity.MandatoryAttributeUnlinkPolicyRule
import io.jmix.lint.core.rules.entity.UniqueEntityNameRule
import io.jmix.lint.core.rules.fetchplan.AttributeNotExistsInFetchPlanRule
import io.jmix.lint.core.rules.menu.DuplicatedMenuItemRule
import io.jmix.lint.core.rules.menu.MenuItemIconRule
import io.jmix.lint.core.rules.view.InvalidEventHandlerRule
import io.jmix.lint.core.rules.view.InvalidInstalledDelegateRule
import io.jmix.lint.core.rules.view.PropertyFilterOperationRule
import io.jmix.lint.core.rules.view.ScreenControllerInjectsRule
import io.jmix.lint.core.rules.view.UiControllerClassAnnotationsRule
import io.jmix.lint.core.rules.view.ViewControllerRule
import io.jmix.lint.core.rules.view.ViewDescriptorRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path

/**
 * The severity of each rule and of each check of a rule (DESIGN.md, "Severity"): [ERROR] where Jmix or the database
 * throws, [WARNING] where the application works, but wrongly, [INFO] where nothing changes at runtime.
 */
class SeveritiesTest {

    @Test
    fun `every rule has the severity of the worst of its checks`() {
        val expected = DEFAULTS.entries.flatMap { (severity, ids) -> ids.map { it to severity } }.toMap()

        assertEquals(expected, BuiltInRules.all.associate { it.info.id to it.info.defaultSeverity })
    }

    @Test
    fun `checks of a rule that reports several have their own severity`() {
        for ((rule, fixture, checks) in CHECKS) {
            val findings = RuleFixtures.run(rule, fixture)
            val matched = HashSet<String>()
            for (finding in findings) {
                val check = checks.entries.firstOrNull { finding.message.startsWith(it.key) }
                    ?: error("${rule.info.id} in $fixture: no severity for \"${finding.message}\"")
                matched += check.key
                assertEquals(check.value, finding.severity) { "${rule.info.id} in $fixture: ${finding.message} (${finding.target})" }
            }
            assertTrue(matched.containsAll(checks.keys)) { "${rule.info.id} in $fixture: no finding of ${checks.keys - matched}" }
        }
    }

    @Test
    fun `a field that a fetch plan doesn't load is an error, a reference that it doesn't load a warning`() {
        val severities = RuleFixtures.run(AttributeNotExistsInFetchPlanRule(), "planattrs").associate { it.target to it.severity }

        fun at(element: String) = severities.getValue("io/jmix/lint/fixtures/planattrs/pa-customer-list-view.xml#$element")

        // Local attributes, "Cannot get unfetched attribute": `email`, a generated UUID that isn't loaded with the id;
        // `total` and `deletedBy` of the orders the plan loads; `code` of the group the plan loads with `_instance_name`
        assertEquals(ERROR, at("emailField@54"))
        assertEquals(ERROR, at("tokenField@76"))
        assertEquals(ERROR, at("orderDeletedByField@75"))
        assertEquals(ERROR, at("column@41"))
        assertEquals(ERROR, at("column@39"))
        // `location` depends on the embedded `address`, which the plan doesn't load
        assertEquals(ERROR, at("column@44"))
        // References that Jmix loads lazily: the group with `_base`, the orders that `lastOrder` depends on
        assertEquals(WARNING, at("baseGroupCodeField@66"))
        assertEquals(WARNING, at("lastOrderField@57"))
    }

    @Test
    fun `a property filter operation is an error where Jmix fails to load it`(@TempDir dir: Path) {
        fun severities(vararg classesDirs: Path) =
            RuleFixtures.run(PropertyFilterOperationRule(), "flowviews", classesDirs.toList().ifEmpty { RuleFixtures.classesDirs })
                .associate { it.message.removePrefix("Non-appropriate operation type ") to it.severity }

        // Jmix 3.0 and later: an operation that isn't a constant of the enum, an operation the property doesn't have
        // in a generic filter, which gets its data loader before its operation; warnings where it gets it after
        val jmix30 = severities()
        assertEquals(ERROR, jmix30["\"LIKE\" for the property \"number\""])
        assertEquals(ERROR, jmix30["\"LESS\" for the property \"number\""])
        assertEquals(setOf(WARNING), (jmix30 - "\"LIKE\" for the property \"number\"" - "\"LESS\" for the property \"number\"").values.toSet())

        // Without jmix-flowui the latest version
        val withoutJmix = dir.resolve("withoutJmix")
        RuleFixtures.copyClasses(listOf("io.jmix.lint.fixtures.flowviews"), withoutJmix)
        assertEquals(jmix30, severities(withoutJmix))

        // Jmix 2.x doesn't check the operation in PropertyFilter
        val jmix2 = dir.resolve("jmix2")
        RuleFixtures.copyClasses(listOf("io.jmix.flowui.component.propertyfilter", "io.jmix.lint.fixtures.flowviews"), jmix2)
        RuleFixtures.writeEmptyClass("io.jmix.flowui.component.propertyfilter.PropertyFilter", jmix2)
        assertEquals(jmix30 + ("\"LESS\" for the property \"number\"" to WARNING), severities(jmix2))
    }

    @Test
    fun `an entity name of two entities is an error where the application fails to start`(@TempDir dir: Path) {
        RuleFixtures.assertMatchesExpectations(UniqueEntityNameRule(), "entitynames")

        fun severities(vararg libraries: Path) = RuleFixtures.run(UniqueEntityNameRule(), "entitynames", libraries = libraries.toList())
            .associate { it.target!!.substringBefore('@').substringAfterLast('.') to it.severity }

        // Before Jmix 3.1, or without Jmix on the classpath, the JPA entities of one data store only
        val before = mapOf(
            "EnDto" to WARNING, "EnOtherDto" to WARNING, "EnOrder" to ERROR, "EnOtherOrder" to ERROR,
            "EnReport" to WARNING, "EnArchivedReport" to WARNING,
        )
        assertEquals(before, severities())
        assertEquals(before, severities(metaModelLoader(dir.resolve("jmix30"), checksNames = false)))
        assertEquals(before.mapValues { ERROR }, severities(metaModelLoader(dir.resolve("jmix31"), checksNames = true)))
    }

    /** A directory with Jmix's `MetaModelLoader`, with the message of its check of entity names (Jmix 3.1) or without. */
    private fun metaModelLoader(dir: Path, checksNames: Boolean): Path {
        val classFile = javassist.bytecode.ClassFile(false, "io.jmix.core.impl.MetaModelLoader", null)
        if (checksNames) classFile.constPool.addStringInfo("Duplicate entity name '%s' for classes %s and %s")
        val file = dir.resolve("io/jmix/core/impl/MetaModelLoader.class")
        Files.createDirectories(file.parent)
        DataOutputStream(Files.newOutputStream(file)).use(classFile::write)
        return dir
    }

    private data class Checks(val rule: Rule, val fixture: String, val severities: Map<String, Severity>)

    private companion object {
        val DEFAULTS = mapOf(
            ERROR to setOf(
                "JmixUnknownPropertyDatatype", "JmixUniqueEntityName", "JmixDesignTimeRoleDuplicatedCode",
                "JmixInstanceNameCyclicReferences", "JmixDuplicateFetchPlanProperty", "JmixFetchPlanEntityReference",
                "JmixFetchPlanNameAttribute", "JmixFetchPlanClassAttribute", "JmixMenuItemIcon",
                "JmixProvidedAttributeForFragmentInspection", "JmixPropertyFilterOperation", "JmixDesignTimeReports",
                "JmixRepositoryPageableParameterMissing", "JmixLintMalformedXml", "JmixEntityIdMissing",
                "JmixInvalidEventHandler", "JmixInvalidInstalledDelegate", "JmixScreenControllerInjects",
                "JmixUiControllerClassAnnotations", "JmixAttributeNotExistsInFetchPlan", "JmixEntityColumnName",
                "JmixDuplicatedMenuItem", "JmixFlowViewController", "JmixMandatoryAttributeUnlinkPolicy",
                "JmixFlowViewDescriptor",
            ),
            WARNING to setOf(
                "JmixIncorrectCreateEntity", "JmixIncorrectCreateGuiComponent", "JmixInvalidEventListener",
                "JmixReassignmentInjectVariable", "JmixRepositoryIdType", "JmixUnusedSaveResult",
                "ClashingAttributeInspection", "JmixDeclaringEnumClass", "JmixDuplicatedVersionAnnotation",
                "JmixEntityFieldWithoutAnnotation", "JmixEntityUniqueColumnIndex", "JmixFetchEntityAttribute",
                "JmixIndexOfMissingColumn", "JmixInstanceName", "LombokDataInspection", "LombokEqualsAndHashCodeInspection",
                "JmixManualEqualsHashcodeListener", "JmixMappedSuperclassEntityWithoutInheritors", "JmixTableNameLength",
                "JmixIndexNameLength", "JmixReplaceEntityInSameProject", "JmixReservedEntityAnnotationName",
                "JmixToManyCollectionInitialization", "JmixUniqueTableName", "JmixDuplicateFetchPlanName",
                "JmixDataModelLocalizedMessageMissing", "DuplicateMessageKeyInspection",
                "MissingMessagePropertyFileInspection", "JmixDataLoadInRowLevelPredicate",
                "JmixDataLoadInGridColumnRenderer", "JmixDesignTimeRoleAbsentScreenInspection",
                "JmixDesignTimeRoleDuplicatedName", "JmixDesignTimeRoleScreenPolicy", "TransactionalAnnotationUsageInspection",
            ),
            INFO to setOf(
                "JmixInternalElementUsage", "JmixExperimentalElementUsage", "JmixRedundantAnnotation",
                "JmixUnnecessaryFetchPlanProperty", "JmixDesignTimeRoleEntityAttributePolicy",
                "JmixDesignTimeRoleExcessPermission", "JmixFlowThemeUtilityClasses", "JmixTooManyComponentRenderersInGrid",
            ),
        )

        val EVENT_HANDLER = mapOf(
            "Unable to find specified ui component" to ERROR,
            "Handlers for component inside lazy tab are not available" to ERROR,
            "Event Handler must have single argument with type that extends java.util.EventObject" to WARNING,
            // The event types a target publishes
            "Event Handler must have single argument with type that extends " to ERROR,
            "Event Handler must be located only inside UI controller" to WARNING,
            "Event Handler must have void return type" to INFO,
        )

        val INSTALLED_DELEGATE = mapOf(
            "Unable to find specified ui component" to ERROR,
            "Unable to find installation point for delegate" to ERROR,
            "Install handler must accept parameters" to ERROR,
            "Installation point must be a method" to ERROR,
            "Delegate can be installed only inside UI controller" to WARNING,
        )

        val INJECTS = mapOf(
            "Component cannot be found in view descriptor" to ERROR,
            "Component cannot be injected because it is located inside of lazy tab" to ERROR,
            "Injected type is incorrect" to ERROR,
            // Since Jmix 3.0, which the fixtures stand for; an INFO in 2.3 to 2.8 (ViewRulesTest)
            "MessageBundle should be injected with" to ERROR,
        )

        val CHECKS = listOf(
            Checks(InvalidEventHandlerRule(), "flowviews", EVENT_HANDLER - "Event Handler must have single argument with type that extends "),
            Checks(
                InvalidEventHandlerRule(),
                "flowevents",
                mapOf("Unable to find specified ui component" to ERROR, "Event Handler must have single argument with type that extends " to ERROR),
            ),
            Checks(InvalidInstalledDelegateRule(), "flowinstalls", INSTALLED_DELEGATE - "Delegate can be installed only inside UI controller"),
            Checks(
                InvalidInstalledDelegateRule(),
                "flowinjects",
                INSTALLED_DELEGATE - "Install handler must accept parameters" - "Installation point must be a method",
            ),
            Checks(ScreenControllerInjectsRule(), "flowinjects", INJECTS - "Injected type is incorrect"),
            Checks(ScreenControllerInjectsRule(), "flowtypes", mapOf("Injected type is incorrect" to ERROR)),
            Checks(
                UiControllerClassAnnotationsRule(),
                "flowviews",
                mapOf(
                    "Unable to find specified component" to ERROR,
                    "Unable to find specified data container" to ERROR,
                    "This annotation can be used only in Jmix UI controllers" to WARNING,
                ),
            ),
            Checks(
                EntityColumnNameRule(),
                "columnname",
                mapOf(
                    "Attribute with the column name TITLE not unique" to ERROR,
                    "Attribute with the column name KIND equals discriminator" to WARNING,
                    "Attribute with the column name DTYPE equals discriminator" to WARNING,
                    "Discriminator column name equals" to WARNING,
                ),
            ),
            Checks(EntityColumnNameRule(), "namelength", mapOf("The length of the column name" to WARNING)),
            Checks(
                DuplicatedMenuItemRule(),
                "menu",
                mapOf(
                    "Menu already contains menu item Order.list" to ERROR,
                    "Menu already contains menu item customers" to ERROR,
                    // Menus that Jmix merges
                    "Menu already contains menu item reports" to WARNING,
                ),
            ),
            Checks(
                MenuItemIconRule(),
                "menu",
                mapOf("<icon> tag should have exactly one subtag" to ERROR, "Icon attribute can not be empty" to WARNING),
            ),
            Checks(
                ViewControllerRule(),
                "views",
                mapOf(
                    "Duplicated @Route value \"orders\"" to ERROR,
                    "Duplicated @Route value \"products\"" to ERROR,
                    // A view that replaces another
                    "Duplicated @Route value \"customers\"" to WARNING,
                ),
            ),
            Checks(ViewControllerRule(), "flowtypes", mapOf("Fragment content type" to ERROR)),
            Checks(
                MandatoryAttributeUnlinkPolicyRule(),
                "unlink",
                mapOf("@JoinColumn(nullable = false)" to ERROR, "@ManyToOne(optional = false)" to ERROR, "@NotNull" to WARNING),
            ),
            Checks(
                ViewDescriptorRule(),
                "flowviews",
                mapOf(
                    "Query in itemsQuery must contain the :searchString parameter" to ERROR,
                    "Duplicated attribute" to ERROR,
                    "Duplicated column with id" to ERROR,
                    "Fragment content can not have more than one child tag" to ERROR,
                    "Component with id" to ERROR,
                    "Referenced component should be" to ERROR,
                    "Detail action can be placed only inside detail view" to ERROR,
                    "Duplicate id" to WARNING,
                    "Empty collection loader" to WARNING,
                    "The corresponding data loader is read-only" to WARNING,
                    "Nested data container" to WARNING,
                    "A \"boardRow\" element" to WARNING,
                    "emptyStateComponent can not contain" to WARNING,
                    "tab can not contain" to WARNING,
                    "Values outside the range" to INFO,
                    "Title and Subtitle" to INFO,
                    "labelsPosition=\"ASIDE\"" to INFO,
                    "maxColumns only works" to INFO,
                    "\"" to INFO,
                ),
            ),
            // The children the UI kits allow
            Checks(ViewDescriptorRule(), "flowstructure", mapOf("<" to WARNING)),
        )
    }
}
