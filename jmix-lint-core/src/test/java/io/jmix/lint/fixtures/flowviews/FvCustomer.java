package io.jmix.lint.fixtures.flowviews;

import io.jmix.core.FileRef;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@JmixEntity
@Entity(name = "fv_Customer")
public class FvCustomer {
    @Id
    private UUID id;

    @InstanceName
    private String name;

    private int age;

    private Integer rating;

    private boolean active;

    private LocalDate birthDate;

    private LocalTime callTime;

    private FvStatus status;

    private FileRef photo;

    @OneToMany(mappedBy = "customer")
    private List<FvOrder> orders;
}
