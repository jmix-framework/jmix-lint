package io.jmix.lint.fixtures.mappedsuper;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;

import java.util.UUID;

@JmixEntity
@MappedSuperclass
class OrphanBase { // expect: JmixMappedSuperclassEntityWithoutInheritors
    @Id
    private UUID id;
}

@JmixEntity
@MappedSuperclass
class UsedBase {
    @Id
    private UUID id;
}

@JmixEntity
@MappedSuperclass
class MiddleBase extends UsedBase {
}

@JmixEntity
@Entity
class UsingEntity extends MiddleBase {
}
