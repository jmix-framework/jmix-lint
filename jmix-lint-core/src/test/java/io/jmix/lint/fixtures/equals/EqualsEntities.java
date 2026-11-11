package io.jmix.lint.fixtures.equals;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.util.UUID;

@JmixEntity
@Entity
class EqualsEntity {
    @Id
    private UUID id;

    @Override
    public boolean equals(Object o) { // expect: JmixManualEqualsHashcodeListener
        return this == o;
    }

    @Override
    public int hashCode() { // expect: JmixManualEqualsHashcodeListener
        return 1;
    }
}

@JmixEntity
class EqualsDto {
    @Override
    public boolean equals(Object o) {
        return this == o;
    }

    @Override
    public int hashCode() {
        return 1;
    }
}
