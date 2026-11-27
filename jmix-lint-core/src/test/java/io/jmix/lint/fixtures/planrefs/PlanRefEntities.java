package io.jmix.lint.fixtures.planrefs;

import io.jmix.core.metamodel.annotation.DependsOnProperties;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

import java.math.BigDecimal;
import java.util.UUID;

@JmixEntity
@Entity
class PrOrder {
    @Id
    private UUID id;

    @InstanceName
    private String number;

    private BigDecimal total;

    @ManyToOne
    private PrCustomer customer;
}

@JmixEntity
@Entity
class PrGroup {
    @Id
    private UUID id;

    @InstanceName
    private String title;
}

@JmixEntity
@Embeddable
class PrAddress {
    private String city;
}

enum PrStatus {
    ACTIVE, CLOSED
}

/** Its instance name is made of a reference: the built-in fetch plans load the reference too. */
@JmixEntity
@Entity
class PrLine {
    @Id
    private UUID id;

    @ManyToOne
    private PrProduct product;

    private Integer quantity;

    @ManyToOne
    private PrOrder order;

    @InstanceName
    @DependsOnProperties({"product", "quantity"})
    public String getDisplayName() {
        return product + " x " + quantity;
    }
}

@JmixEntity
@Entity
class PrProduct {
    @Id
    private UUID id;

    @InstanceName
    private String name;

    @ManyToOne
    private PrGroup supplier;
}
