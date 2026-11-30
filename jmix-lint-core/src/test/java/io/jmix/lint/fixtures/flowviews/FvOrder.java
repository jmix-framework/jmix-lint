package io.jmix.lint.fixtures.flowviews;

import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

import java.util.List;
import java.util.UUID;

@JmixEntity
@Entity(name = "fv_Order")
public class FvOrder {
    @Id
    private UUID id;

    @InstanceName
    private String number;

    @ManyToOne
    private FvCustomer customer;

    @OneToMany(mappedBy = "order")
    private List<FvLine> lines;
}
