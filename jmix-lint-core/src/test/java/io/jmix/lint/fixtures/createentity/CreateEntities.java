package io.jmix.lint.fixtures.createentity;

import io.jmix.core.entity.KeyValueEntity;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.util.UUID;

@JmixEntity
@Entity
class CreatedCustomer {
    @Id
    private UUID id;
}

@JmixEntity
class CreatedDto {
}

class PlainObject {
}

class EntityFactory {
    Object entity() {
        return new CreatedCustomer(); // expect: JmixIncorrectCreateEntity
    }

    Object dto() {
        return new CreatedDto(); // expect: JmixIncorrectCreateEntity
    }

    Object plain() {
        return new PlainObject();
    }

    Object keyValue() {
        return new KeyValueEntity();
    }
}
