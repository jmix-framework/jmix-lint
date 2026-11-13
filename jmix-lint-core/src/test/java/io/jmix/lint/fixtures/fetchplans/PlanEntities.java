package io.jmix.lint.fixtures.fetchplans;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.util.UUID;

@JmixEntity(name = "fp_Customer")
@Entity
class PlanCustomer {
    @Id
    private UUID id;
}

@JmixEntity
@Entity
class PlanOrder {
    @Id
    private UUID id;
}
