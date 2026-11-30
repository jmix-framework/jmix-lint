package io.jmix.lint.fixtures.flowviews;

import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

import java.util.UUID;

@JmixEntity
@Entity(name = "fv_Line")
public class FvLine {
    @Id
    private UUID id;

    @InstanceName
    private String product;

    @ManyToOne
    private FvOrder order;
}
