package io.jmix.lint.fixtures.enhanced;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.util.UUID;

/** Enhanced by the test (see RuleFixtures.enhance): hashCode(), toString() and _persistence_* get added. */
@JmixEntity
@Entity
public class EnhancedEntity {
    @Id
    private UUID id;

    @Column(name = "NAME")
    private String name;

    @Override
    public boolean equals(Object o) { // expect: JmixManualEqualsHashcodeListener
        return this == o;
    }
}
