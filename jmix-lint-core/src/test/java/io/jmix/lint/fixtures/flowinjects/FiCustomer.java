package io.jmix.lint.fixtures.flowinjects;

import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.util.UUID;

@JmixEntity(name = "fi_Customer")
@Entity
public class FiCustomer {
    @Id
    private UUID id;

    @InstanceName
    private String name;
}
