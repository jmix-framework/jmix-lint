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

package io.jmix.lint.core.jmix

/** Fully qualified names of Jmix framework types that rules look for. */
object Jmix {
    const val JMIX_ENTITY = "io.jmix.core.metamodel.annotation.JmixEntity"
    const val JMIX_PROPERTY = "io.jmix.core.metamodel.annotation.JmixProperty"
    const val JMIX_ID = "io.jmix.core.entity.annotation.JmixId"
    const val INSTANCE_NAME = "io.jmix.core.metamodel.annotation.InstanceName"
    const val DEPENDS_ON_PROPERTIES = "io.jmix.core.metamodel.annotation.DependsOnProperties"
    const val REPLACE_ENTITY = "io.jmix.core.entity.annotation.ReplaceEntity"
    const val ON_DELETE = "io.jmix.core.entity.annotation.OnDelete"
    const val ON_DELETE_INVERSE = "io.jmix.core.entity.annotation.OnDeleteInverse"
    const val ENUM_CLASS = "io.jmix.core.metamodel.datatype.EnumClass"
    const val DATA_MANAGER = "io.jmix.core.DataManager"
    const val UNCONSTRAINED_DATA_MANAGER = "io.jmix.core.UnconstrainedDataManager"
    const val SAVE_CONTEXT = "io.jmix.core.SaveContext"
    const val SUBSCRIPTION = "io.jmix.core.common.event.Subscription"
    const val INTERNAL = "io.jmix.core.annotation.Internal"
    const val JMIX_DATA_REPOSITORY = "io.jmix.core.repository.JmixDataRepository"
    const val KEY_VALUE_ENTITY = "io.jmix.core.entity.KeyValueEntity"
    const val JMIX_MODULE = "io.jmix.core.annotation.JmixModule"
    const val MESSAGE_SOURCE_BASENAMES = "io.jmix.core.annotation.MessageSourceBasenames"
    const val JMIX_GENERATED_VALUE = "io.jmix.core.entity.annotation.JmixGeneratedValue"
    const val STORE = "io.jmix.core.metamodel.annotation.Store"
    const val MAIN_DATA_STORE = "main"
    const val TENANT_ID = "io.jmix.core.annotation.TenantId"
    const val DELETED_BY = "io.jmix.core.annotation.DeletedBy"
    const val DELETED_DATE = "io.jmix.core.annotation.DeletedDate"
    const val JMIX_EMBEDDED = "io.jmix.core.entity.annotation.JmixEmbedded"
    const val DATATYPE_DEF = "io.jmix.core.metamodel.annotation.DatatypeDef"
    const val PROPERTY_DATATYPE = "io.jmix.core.metamodel.annotation.PropertyDatatype"
    const val FILE_REF = "io.jmix.core.FileRef"

    /** Lazy-loading collections for to-many attributes (in `io.jmix.data.impl.lazyloading` before Jmix 2.5). */
    val NOT_INSTANTIATED_COLLECTIONS = setOf(
        "io.jmix.eclipselink.lazyloading.NotInstantiatedList",
        "io.jmix.eclipselink.lazyloading.NotInstantiatedSet",
    )

    const val DELETE_POLICY_UNLINK = "UNLINK"
}

/**
 * JPA annotation names. Jmix 2 uses `jakarta.persistence`; `javax.persistence` is accepted too, as
 * Studio does.
 */
object Jpa {
    val PACKAGES = listOf("jakarta.persistence.", "javax.persistence.")

    val ENTITY = names("Entity")
    val EMBEDDABLE = names("Embeddable")
    val MAPPED_SUPERCLASS = names("MappedSuperclass")
    val ID = names("Id")
    val EMBEDDED_ID = names("EmbeddedId")
    val VERSION = names("Version")
    val COLUMN = names("Column")
    val JOIN_COLUMN = names("JoinColumn")
    val BASIC = names("Basic")
    val ONE_TO_ONE = names("OneToOne")
    val MANY_TO_ONE = names("ManyToOne")
    val ONE_TO_MANY = names("OneToMany")
    val MANY_TO_MANY = names("ManyToMany")
    val JOIN_COLUMNS = names("JoinColumns")
    val TABLE = names("Table")
    val TRANSIENT = names("Transient")
    val ELEMENT_COLLECTION = names("ElementCollection")
    val DISCRIMINATOR_COLUMN = names("DiscriminatorColumn")
    val EMBEDDED = names("Embedded")
    val INHERITANCE = names("Inheritance")
    val PRIMARY_KEY_JOIN_COLUMN = names("PrimaryKeyJoinColumn")
    val ATTRIBUTE_OVERRIDE = names("AttributeOverride")
    val ATTRIBUTE_OVERRIDES = names("AttributeOverrides")
    val ASSOCIATION_OVERRIDE = names("AssociationOverride")
    val ASSOCIATION_OVERRIDES = names("AssociationOverrides")

    /** JPA's default name of the discriminator column. */
    const val DEFAULT_DISCRIMINATOR_COLUMN = "DTYPE"

    const val FETCH = "fetch"
    const val MAPPED_BY = "mappedBy"
    const val NULLABLE = "nullable"
    const val OPTIONAL = "optional"
    const val LAZY = "LAZY"
    const val EAGER = "EAGER"

    private fun names(simpleName: String): Array<String> = PACKAGES.map { it + simpleName }.toTypedArray()
}

object Validation {
    val NOT_NULL = arrayOf("javax.validation.constraints.NotNull", "jakarta.validation.constraints.NotNull")
}

/** Jmix Flow UI types. */
object FlowUi {
    const val VIEW = "io.jmix.flowui.view.View"
    const val VIEW_CONTROLLER = "io.jmix.flowui.view.ViewController"
    const val FRAGMENT = "io.jmix.flowui.fragment.Fragment"
    const val VIEW_COMPONENT = "io.jmix.flowui.view.ViewComponent"
    const val VIEW_DESCRIPTOR = "io.jmix.flowui.view.ViewDescriptor"
    const val FRAGMENT_DESCRIPTOR = "io.jmix.flowui.fragment.FragmentDescriptor"
    const val STANDARD_DETAIL_VIEW = "io.jmix.flowui.view.StandardDetailView"
    const val SUBSCRIBE = "io.jmix.flowui.view.Subscribe"
    const val INSTALL = "io.jmix.flowui.view.Install"
    const val EDITED_ENTITY_CONTAINER = "io.jmix.flowui.view.EditedEntityContainer"
    const val LOOKUP_COMPONENT = "io.jmix.flowui.view.LookupComponent"
    const val SUPPLY = "io.jmix.flowui.view.Supply"
    const val DATA_CONTEXT = "io.jmix.flowui.model.DataContext"
    const val DATA_GRID_COLUMN = "io.jmix.flowui.component.grid.DataGridColumn"
    const val INSTALL_SUBJECT = "io.jmix.flowui.model.InstallSubject"
    const val LIST_VIEW_TEMPLATE = "io.jmix.flowui.view.template.ListViewTemplate"
    const val DETAIL_VIEW_TEMPLATE = "io.jmix.flowui.view.template.DetailViewTemplate"
    const val ACTION_TYPE = "io.jmix.flowui.action.ActionType"

    /** `io.jmix.flowui.themes` from Jmix 2.5, which added it, to 2.x; `io.jmix.flowui.theme` since 3.0. */
    val THEME_UTILITY_CLASSES = arrayOf("io.jmix.flowui.theme.ThemeUtilityClasses", "io.jmix.flowui.themes.ThemeUtilityClasses")
}

/**
 * The metadata Jmix ships with its UI kits for Studio (`io.jmix.flowui.kit.meta` of `jmix-flowui-kit`): interfaces
 * annotated `@StudioUiKit` whose methods describe the components, elements, actions, data components and facets of
 * Flow UI descriptors. The annotations have CLASS retention.
 */
object StudioMeta {
    private const val PACKAGE = "io.jmix.flowui.kit.meta."
    const val UI_KIT = PACKAGE + "StudioUiKit"
    const val COMPONENT = PACKAGE + "StudioComponent"
    const val ELEMENT = PACKAGE + "StudioElement"
    const val ACTION = PACKAGE + "StudioAction"
    const val DATA_COMPONENT = PACKAGE + "StudioDataComponent"
    const val FACET = PACKAGE + "StudioFacet"
    const val ELEMENTS_GROUP = PACKAGE + "StudioElementsGroup"
    const val ACTIONS_GROUP = PACKAGE + "StudioActionsGroup"
    const val PROPERTY_GROUP = PACKAGE + "StudioPropertyGroup"
    const val BASE_ACTION = "io.jmix.flowui.kit.action.BaseAction"
    const val IGNORE = PACKAGE + "StudioIgnore"
}

object Vaadin {
    const val COMPONENT = "com.vaadin.flow.component.Component"
    const val ROUTE = "com.vaadin.flow.router.Route"
    const val SELECTION_EVENT = "com.vaadin.flow.data.selection.SelectionEvent"
    const val SELECTION_LISTENER = "com.vaadin.flow.data.selection.SelectionListener"
    const val COMPONENT_EVENT = "com.vaadin.flow.component.ComponentEvent"
    const val REGISTRATION = "com.vaadin.flow.shared.Registration"
    const val GRID = "com.vaadin.flow.component.grid.Grid"
    const val RENDERER = "com.vaadin.flow.data.renderer.Renderer"
    const val COMPONENT_RENDERER = "com.vaadin.flow.data.renderer.ComponentRenderer"
}

object Spring {
    const val REPOSITORY = "org.springframework.data.repository.Repository"
    const val PAGE = "org.springframework.data.domain.Page"
    const val PAGEABLE = "org.springframework.data.domain.Pageable"
    const val EVENT_LISTENER = "org.springframework.context.event.EventListener"
    const val TRANSACTIONAL_EVENT_LISTENER = "org.springframework.transaction.event.TransactionalEventListener"
    const val TRANSACTIONAL = "org.springframework.transaction.annotation.Transactional"
    const val SPRING_BOOT_APPLICATION = "org.springframework.boot.autoconfigure.SpringBootApplication"
    const val CREATED_BY = "org.springframework.data.annotation.CreatedBy"
    const val CREATED_DATE = "org.springframework.data.annotation.CreatedDate"
    const val LAST_MODIFIED_BY = "org.springframework.data.annotation.LastModifiedBy"
    const val LAST_MODIFIED_DATE = "org.springframework.data.annotation.LastModifiedDate"
    const val AUTOWIRED = "org.springframework.beans.factory.annotation.Autowired"
    const val APPLICATION_EVENT = "org.springframework.context.ApplicationEvent"
}

/** Design-time resource roles: annotations of `jmix-security` and `jmix-securityflowui`. */
object Security {
    const val RESOURCE_ROLE = "io.jmix.security.role.annotation.ResourceRole"
    const val ENTITY_ATTRIBUTE_POLICY = "io.jmix.security.role.annotation.EntityAttributePolicy"
    const val SPECIFIC_POLICY = "io.jmix.security.role.annotation.SpecificPolicy"
    const val MENU_POLICY = "io.jmix.securityflowui.role.annotation.MenuPolicy"
    const val VIEW_POLICY = "io.jmix.securityflowui.role.annotation.ViewPolicy"
    const val ROW_LEVEL_ROLE = "io.jmix.security.role.annotation.RowLevelRole"
    const val PREDICATE_ROW_LEVEL_POLICY = "io.jmix.security.role.annotation.PredicateRowLevelPolicy"
}

/**
 * The annotations of the classes on the compile classpath that rules compare the module's classes with
 * ([io.jmix.lint.core.LintContext.classpathIndex]).
 */
val CLASSPATH_INDEX_ANNOTATIONS: Set<String> = setOf(
    Jmix.JMIX_ENTITY, *Jpa.ENTITY, Jmix.DATATYPE_DEF, Security.RESOURCE_ROLE, Security.ROW_LEVEL_ROLE,
    Reports.REPORT_DEF, FlowUi.VIEW_CONTROLLER, FlowUi.LIST_VIEW_TEMPLATE, FlowUi.DETAIL_VIEW_TEMPLATE,
    Vaadin.ROUTE, Spring.SPRING_BOOT_APPLICATION, StudioMeta.UI_KIT, FlowUi.ACTION_TYPE,
)

/** Report definitions in code: annotations of `jmix-reports`. */
object Reports {
    private const val PACKAGE = "io.jmix.reports.annotation."
    const val REPORT_DEF = PACKAGE + "ReportDef"
    const val BAND_DEF = PACKAGE + "BandDef"
    const val BAND_DEFS = PACKAGE + "RepeatableBandDef"
    const val TEMPLATE_DEF = PACKAGE + "TemplateDef"
    const val TEMPLATE_DEFS = PACKAGE + "RepeatableTemplateDef"
    const val INPUT_PARAMETER_DEF = PACKAGE + "InputParameterDef"
    const val INPUT_PARAMETER_DEFS = PACKAGE + "RepeatableInputParameterDef"
    val DELEGATES = arrayOf(
        PACKAGE + "ReportDelegate", PACKAGE + "InputParameterDelegate", PACKAGE + "TemplateDelegate",
        PACKAGE + "DataSetDelegate", PACKAGE + "ValueFormatDelegate",
    )
}

/** Annotations of fields that a container injects (Studio's `SpringUtils.isInjected`). */
object Injection {
    val FIELD_ANNOTATIONS: Array<String> = arrayOf(
        Spring.AUTOWIRED,
        "javax.annotation.Resource", "jakarta.annotation.Resource",
        "javax.inject.Inject", "jakarta.inject.Inject",
        "javax.inject.Named", "jakarta.inject.Named",
        "javax.persistence.PersistenceContext", "jakarta.persistence.PersistenceContext",
        FlowUi.VIEW_COMPONENT,
    )
}

/** Lombok annotations; Lombok keeps them in the source only. */
object Lombok {
    const val DATA = "lombok.Data"
    const val EQUALS_AND_HASH_CODE = "lombok.EqualsAndHashCode"
}
