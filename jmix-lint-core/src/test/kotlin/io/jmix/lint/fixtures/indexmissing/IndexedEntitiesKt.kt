package io.jmix.lint.fixtures.indexmissing

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table

@JmixEntity
@Entity(name = "im_OrderKt")
@Table(
    name = "IM_ORDER_KT",
    indexes = [
        Index(name = "IDX_IM_ORDER_KT_NOTE", columnList = "NOTE"),
        Index(name = "IDX_IM_ORDER_KT_CUSTOMER", columnList = "CUSTOMER_ID"),
        Index(name = "IDX_IM_ORDER_KT_MISSING", columnList = "MISSING_KT"), // expect: JmixIndexOfMissingColumn
    ],
)
open class IndexedOrderKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null

    var note: String? = null

    @ManyToOne(fetch = FetchType.LAZY)
    var customer: IndexedCustomerKt? = null
}

@JmixEntity
@Entity(name = "im_CustomerKt")
@Table(name = "IM_CUSTOMER_KT")
open class IndexedCustomerKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null
}
