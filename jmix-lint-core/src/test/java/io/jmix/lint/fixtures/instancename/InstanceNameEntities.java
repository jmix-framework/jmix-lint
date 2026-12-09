package io.jmix.lint.fixtures.instancename;

import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;

import java.util.UUID;

@JmixEntity
@Entity
class NamelessEntity { // expect: JmixInstanceName
    @Id
    private UUID id;

    @Column(name = "CODE")
    private String code;

    // Listed after code: name first
    @Column(name = "NAME")
    private String name;

    // Not a String: not listed
    @Column(name = "AMOUNT")
    private Integer amount;
}

@JmixEntity
@Entity
class NamedByField {
    @Id
    private UUID id;

    @InstanceName
    @Column(name = "NAME")
    private String name;
}

@JmixEntity
@Entity
class NamedByMethod {
    @Id
    private UUID id;

    @Column(name = "FIRST_NAME")
    private String firstName;

    @InstanceName
    public String getCaption() {
        return firstName;
    }
}

@JmixEntity
@MappedSuperclass
class NamedBase {
    @Id
    private UUID id;

    @InstanceName
    @Column(name = "NAME")
    private String name;
}

@JmixEntity
@Entity
class InheritsName extends NamedBase {
}

@JmixEntity
@MappedSuperclass
class UnnamedBase {
    @Id
    private UUID id;
}

@JmixEntity
class NamelessDto { // expect: JmixInstanceName
    private String value;
}
