package io.jmix.lint.fixtures.viewextends;

import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.math.BigDecimal;
import java.util.UUID;

@JmixEntity(name = "ve_Order")
@Entity
public class VeOrder {
    @Id
    private UUID id;

    @InstanceName
    private String number;

    private BigDecimal total;

    private String note;

    private String status;
}
