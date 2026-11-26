package io.jmix.lint.fixtures.clashing

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.MappedSuperclass
import jakarta.persistence.Table

@JmixEntity
@MappedSuperclass
abstract class BaseEntityKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null

    @Column(name = "NAME")
    open var name: String? = null
}

@JmixEntity
@Entity(name = "cl_ChildKt")
@Table(name = "CL_CHILD_KT")
open class ChildEntityKt : BaseEntityKt() {
    @Column(name = "CHILD_NAME")
    override var name: String? = null // expect: ClashingAttributeInspection
}
