package io.jmix.lint.fixtures.reserved

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table

@JmixEntity
@Entity(name = "rsv_TableKt")
@Table(name = "TABLE") // expect: JmixReservedEntityAnnotationName
open class TableEntityKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null
}

@JmixEntity
@Entity(name = "Where") // expect: JmixReservedEntityAnnotationName
@Table(name = "RSV_WHERE_KT")
open class WhereEntityKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null
}
