package io.jmix.lint.fixtures.fieldannotation

import io.jmix.core.metamodel.annotation.JmixEntity
import io.jmix.core.metamodel.annotation.JmixProperty
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Transient
import java.util.UUID

@JmixEntity
@Entity
open class PlainFieldEntityKt {
    @Id
    var id: UUID? = null

    var plain: String? = null // expect: JmixEntityFieldWithoutAnnotation

    @Column(name = "NAME")
    var name: String? = null

    @Transient
    @JmixProperty
    var computed: String? = null

    @kotlin.jvm.Transient
    var cache: Any? = null

    val lazyValue: String by lazy { "value" }

    companion object {
        const val CONSTANT = "constant"
    }
}
