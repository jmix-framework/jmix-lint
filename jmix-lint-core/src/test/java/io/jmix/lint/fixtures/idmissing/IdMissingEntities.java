package io.jmix.lint.fixtures.idmissing;

import io.jmix.core.entity.annotation.JmixId;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Table;

import java.util.UUID;

@JmixEntity
@Entity
@Table(name = "NO_ID")
class NoIdEntity { // expect: JmixEntityIdMissing
    @Column(name = "NAME")
    private String name;
}

@JmixEntity
@MappedSuperclass
class BaseWithId {
    @Id
    @Column(name = "ID")
    private UUID id;
}

@JmixEntity
@Entity
class InheritedIdEntity extends BaseWithId {
    @Column(name = "NAME")
    private String name;
}

@JmixEntity
@Embeddable
class AddressWithoutId {
    @Column(name = "CITY")
    private String city;
}

@JmixEntity
class DtoWithoutId { // expect: JmixEntityIdMissing
    private String name;
}

@JmixEntity
class DtoWithJmixId {
    @JmixId
    private UUID id;
}
