package io.jmix.lint.fixtures.planaddonlib;

import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

import java.util.UUID;

// The test's add-on: its fetch plans name these entities, the first by its entity name
@JmixEntity(name = "px_Customer")
@Entity
class PxCustomer {
    @Id
    private UUID id;

    @InstanceName
    private String name;

    private String email;

    private String phone;

    @ManyToOne
    private PxGroup group;
}

@JmixEntity(name = "px_Group")
@Entity
class PxGroup {
    @Id
    private UUID id;

    @InstanceName
    private String title;

    private String code;

    private Integer rank;
}
