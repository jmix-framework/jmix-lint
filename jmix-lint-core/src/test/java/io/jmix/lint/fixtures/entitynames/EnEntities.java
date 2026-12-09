package io.jmix.lint.fixtures.entitynames;

import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.Store;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.util.UUID;

// Two DTO entities: Jmix 3.1 fails to start, earlier versions register the second in place of the first
@JmixEntity(name = "en_Dto") // expect: JmixUniqueEntityName
class EnDto {
}

@JmixEntity(name = "en_Dto") // expect: JmixUniqueEntityName
class EnOtherDto {
}

// Two JPA entities of one data store: EclipseLink fails to start
@JmixEntity
@Entity(name = "en_Order") // expect: JmixUniqueEntityName
class EnOrder {
    @Id
    UUID id;
}

@JmixEntity
@Entity(name = "en_Order") // expect: JmixUniqueEntityName
class EnOtherOrder {
    @Id
    UUID id;
}

// JPA entities of two data stores, each a persistence unit of its own
@JmixEntity
@Entity(name = "en_Report") // expect: JmixUniqueEntityName
class EnReport {
    @Id
    UUID id;
}

@JmixEntity
@Store(name = "archive")
@Entity(name = "en_Report") // expect: JmixUniqueEntityName
class EnArchivedReport {
    @Id
    UUID id;
}
