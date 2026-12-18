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

package io.jmix.lint.core

import io.jmix.lint.core.rules.code.ExperimentalElementUsageRule
import io.jmix.lint.core.rules.code.IncorrectCreateEntityRule
import io.jmix.lint.core.rules.code.InternalElementUsageRule
import io.jmix.lint.core.rules.code.InvalidEventListenerRule
import io.jmix.lint.core.rules.code.RepositoryIdTypeRule
import io.jmix.lint.core.rules.code.RepositoryPageableParameterMissingRule
import io.jmix.lint.core.rules.code.ReassignmentInjectVariableRule
import io.jmix.lint.core.rules.code.UnusedSaveResultRule
import io.jmix.lint.core.rules.entity.ClashingAttributeRule
import io.jmix.lint.core.rules.entity.DeclaringEnumClassRule
import io.jmix.lint.core.rules.entity.DuplicatedVersionAnnotationRule
import io.jmix.lint.core.rules.entity.EntityColumnNameRule
import io.jmix.lint.core.rules.entity.EntityFieldWithoutAnnotationRule
import io.jmix.lint.core.rules.entity.EntityIdMissingRule
import io.jmix.lint.core.rules.entity.EntityUniqueColumnIndexRule
import io.jmix.lint.core.rules.entity.FetchEntityAttributeRule
import io.jmix.lint.core.rules.entity.IndexNameLengthRule
import io.jmix.lint.core.rules.entity.IndexOfMissingColumnRule
import io.jmix.lint.core.rules.entity.InstanceNameCyclicReferencesRule
import io.jmix.lint.core.rules.entity.InstanceNameRule
import io.jmix.lint.core.rules.entity.LombokDataRule
import io.jmix.lint.core.rules.entity.LombokEqualsAndHashCodeRule
import io.jmix.lint.core.rules.entity.MandatoryAttributeUnlinkPolicyRule
import io.jmix.lint.core.rules.entity.ManualEqualsHashCodeRule
import io.jmix.lint.core.rules.entity.MappedSuperclassWithoutInheritorsRule
import io.jmix.lint.core.rules.entity.RedundantAnnotationRule
import io.jmix.lint.core.rules.entity.ReplaceEntityInSameProjectRule
import io.jmix.lint.core.rules.entity.ReservedEntityAnnotationNameRule
import io.jmix.lint.core.rules.entity.UniqueEntityNameRule
import io.jmix.lint.core.rules.entity.UniqueTableNameRule
import io.jmix.lint.core.rules.entity.UnknownPropertyDatatypeRule
import io.jmix.lint.core.rules.entity.TableNameLengthRule
import io.jmix.lint.core.rules.entity.ToManyCollectionInitializationRule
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
import io.jmix.lint.core.rules.reports.DesignTimeReportsRule
import io.jmix.lint.core.rules.security.DataLoadInRowLevelPredicateRule
import io.jmix.lint.core.rules.security.DesignTimeRoleAbsentScreenRule
import io.jmix.lint.core.rules.security.DesignTimeRoleDuplicatedCodeRule
import io.jmix.lint.core.rules.security.DesignTimeRoleDuplicatedNameRule
import io.jmix.lint.core.rules.security.DesignTimeRoleEntityAttributePolicyRule
import io.jmix.lint.core.rules.security.DesignTimeRoleExcessPermissionRule
import io.jmix.lint.core.rules.security.DesignTimeRoleScreenPolicyRule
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
import io.jmix.lint.core.rules.xml.MalformedXmlRule

object BuiltInRules {
    val all: List<Rule> = listOf(
        // Entities
        DeclaringEnumClassRule(),
        DuplicatedVersionAnnotationRule(),
        EntityFieldWithoutAnnotationRule(),
        EntityIdMissingRule(),
        FetchEntityAttributeRule(),
        InstanceNameRule(),
        MandatoryAttributeUnlinkPolicyRule(),
        ManualEqualsHashCodeRule(),
        MappedSuperclassWithoutInheritorsRule(),
        // Data model
        ClashingAttributeRule(),
        EntityColumnNameRule(),
        EntityUniqueColumnIndexRule(),
        IndexNameLengthRule(),
        IndexOfMissingColumnRule(),
        InstanceNameCyclicReferencesRule(),
        LombokDataRule(),
        LombokEqualsAndHashCodeRule(),
        RedundantAnnotationRule(),
        ReplaceEntityInSameProjectRule(),
        ReservedEntityAnnotationNameRule(),
        TableNameLengthRule(),
        ToManyCollectionInitializationRule(),
        UniqueEntityNameRule(),
        UniqueTableNameRule(),
        UnknownPropertyDatatypeRule(),
        // Application code
        ExperimentalElementUsageRule(),
        IncorrectCreateEntityRule(),
        InternalElementUsageRule(),
        InvalidEventListenerRule(),
        ReassignmentInjectVariableRule(),
        RepositoryIdTypeRule(),
        RepositoryPageableParameterMissingRule(),
        UnusedSaveResultRule(),
        // Security roles
        DataLoadInRowLevelPredicateRule(),
        DesignTimeRoleAbsentScreenRule(),
        DesignTimeRoleDuplicatedCodeRule(),
        DesignTimeRoleDuplicatedNameRule(),
        DesignTimeRoleEntityAttributePolicyRule(),
        DesignTimeRoleExcessPermissionRule(),
        DesignTimeRoleScreenPolicyRule(),
        // Reports
        DesignTimeReportsRule(),
        // Flow UI views
        DataLoadInGridColumnRendererRule(),
        IncorrectCreateUiComponentRule(),
        InvalidEventHandlerRule(),
        InvalidInstalledDelegateRule(),
        PropertyFilterOperationRule(),
        ProvidedAttributeRule(),
        ScreenControllerInjectsRule(),
        ThemeUtilityClassesRule(),
        TooManyComponentRenderersRule(),
        TransactionalAnnotationUsageRule(),
        UiControllerClassAnnotationsRule(),
        ViewControllerRule(),
        ViewDescriptorRule(),
        // Resources
        MalformedXmlRule(),
        // Menu
        DuplicatedMenuItemRule(),
        MenuItemIconRule(),
        // Fetch plans
        AttributeNotExistsInFetchPlanRule(),
        DuplicateFetchPlanNameRule(),
        DuplicateFetchPlanPropertyRule(),
        FetchPlanClassAttributeRule(),
        FetchPlanEntityReferenceRule(),
        FetchPlanNameAttributeRule(),
        UnnecessaryFetchPlanPropertyRule(),
        // Localization
        DataModelLocalizedMessageMissingRule(),
        DuplicateMessageKeyRule(),
        MissingMessagePropertyFileRule(),
    )
}
