package io.jmix.lint.core.jmix

/** Fully qualified names of Jmix framework types that rules look for. */
object Jmix {
    const val JMIX_ENTITY = "io.jmix.core.metamodel.annotation.JmixEntity"
    const val JMIX_PROPERTY = "io.jmix.core.metamodel.annotation.JmixProperty"
    const val JMIX_ID = "io.jmix.core.entity.annotation.JmixId"
    const val INSTANCE_NAME = "io.jmix.core.metamodel.annotation.InstanceName"
    const val REPLACE_ENTITY = "io.jmix.core.entity.annotation.ReplaceEntity"
    const val ON_DELETE = "io.jmix.core.entity.annotation.OnDelete"
    const val ON_DELETE_INVERSE = "io.jmix.core.entity.annotation.OnDeleteInverse"
    const val ENUM_CLASS = "io.jmix.core.metamodel.datatype.EnumClass"
    const val DATA_MANAGER = "io.jmix.core.DataManager"
    const val UNCONSTRAINED_DATA_MANAGER = "io.jmix.core.UnconstrainedDataManager"
    const val SAVE_CONTEXT = "io.jmix.core.SaveContext"
    const val JMIX_DATA_REPOSITORY = "io.jmix.core.repository.JmixDataRepository"
    const val KEY_VALUE_ENTITY = "io.jmix.core.entity.KeyValueEntity"
    const val JMIX_MODULE = "io.jmix.core.annotation.JmixModule"
    const val MESSAGE_SOURCE_BASENAMES = "io.jmix.core.annotation.MessageSourceBasenames"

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

    /** `io.jmix.flowui.themes` up to Jmix 2.x, `io.jmix.flowui.theme` since 3.0. */
    val THEME_UTILITY_CLASSES = arrayOf("io.jmix.flowui.theme.ThemeUtilityClasses", "io.jmix.flowui.themes.ThemeUtilityClasses")
}

object Vaadin {
    const val COMPONENT = "com.vaadin.flow.component.Component"
    const val ROUTE = "com.vaadin.flow.router.Route"
}

object Spring {
    const val REPOSITORY = "org.springframework.data.repository.Repository"
    const val PAGE = "org.springframework.data.domain.Page"
    const val PAGEABLE = "org.springframework.data.domain.Pageable"
    const val EVENT_LISTENER = "org.springframework.context.event.EventListener"
    const val TRANSACTIONAL_EVENT_LISTENER = "org.springframework.transaction.event.TransactionalEventListener"
    const val TRANSACTIONAL = "org.springframework.transaction.annotation.Transactional"
    const val SPRING_BOOT_APPLICATION = "org.springframework.boot.autoconfigure.SpringBootApplication"
}
