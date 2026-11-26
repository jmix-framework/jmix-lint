package io.jmix.lint.fixtures.uniqueindex;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@JmixEntity
@Entity(name = "uix_Order")
@Table(name = "UIX_ORDER", indexes = {
        @Index(name = "IDX_UIX_ORDER_CUSTOMER", columnList = "CUSTOMER_ID"), // expect: JmixEntityUniqueColumnIndex
        @Index(name = "IDX_UIX_ORDER_ITEM", columnList = "ITEM_ID", unique = true),
        @Index(name = "IDX_UIX_ORDER_OTHER", columnList = "OTHER_ID"),
        @Index(name = "IDX_UIX_ORDER_PAIR", columnList = "CUSTOMER_ID, ITEM_ID")
})
class IndexedOrder {
    @Id
    @Column(name = "ID")
    private Long id;

    @JoinColumn(name = "CUSTOMER_ID", unique = true)
    @ManyToOne(fetch = FetchType.LAZY)
    private IndexedCustomer customer; // expect: JmixEntityUniqueColumnIndex

    @JoinColumn(name = "ITEM_ID", unique = true)
    @ManyToOne(fetch = FetchType.LAZY)
    private IndexedCustomer item;

    @JoinColumn(name = "OTHER_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private IndexedCustomer other;
}

@JmixEntity
@Entity(name = "uix_Customer")
@Table(name = "UIX_CUSTOMER")
class IndexedCustomer {
    @Id
    @Column(name = "ID")
    private Long id;
}
