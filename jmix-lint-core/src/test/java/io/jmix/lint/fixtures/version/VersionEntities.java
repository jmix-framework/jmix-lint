package io.jmix.lint.fixtures.version;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;

import java.util.UUID;

@JmixEntity
@Entity
class TwoVersions {
    @Id
    private UUID id;

    @Version
    @Column(name = "VERSION")
    private Integer version;

    @Version
    @Column(name = "SECOND_VERSION")
    private Integer secondVersion; // expect: JmixDuplicatedVersionAnnotation
}

@JmixEntity
@MappedSuperclass
class VersionedBase {
    @Id
    private UUID id;

    @Version
    @Column(name = "VERSION")
    private Integer version;
}

@JmixEntity
@Entity
class VersionedChild extends VersionedBase {
    @Version
    @Column(name = "OWN_VERSION")
    private Integer ownVersion; // expect: JmixDuplicatedVersionAnnotation
}

@JmixEntity
@Entity
class InheritsVersion extends VersionedBase {
    @Column(name = "NAME")
    private String name;
}
