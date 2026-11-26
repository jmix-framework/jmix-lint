package io.jmix.lint.fixtures.namelength

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table

@JmixEntity
@Entity(name = "nl_OrderKt")
@Table(name = "NL_ORDER_KT_KKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKK") // expect: JmixTableNameLength
open class LongNamesOrderKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null
}
