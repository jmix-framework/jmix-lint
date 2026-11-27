package io.jmix.lint.fixtures.localization;

import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.JmixProperty;
import io.jmix.core.metamodel.datatype.EnumClass;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Transient;

import java.util.UUID;

@JmixEntity
@Entity
public class LcCustomer {
    private static final String PREFIX = "c";

    @Id
    private UUID id;

    private String name;

    private String email; // expect: JmixDataModelLocalizedMessageMissing

    // Not an attribute: JPA's @Transient without @JmixProperty
    @Transient
    private String temporary;

    // A message in one locale is enough
    @Transient
    @JmixProperty
    private String display;

    @JmixProperty
    public String getFullName() { // expect: JmixDataModelLocalizedMessageMissing
        return PREFIX + name;
    }

    // Nested classes aren't checked, as in Studio
    public enum Kind implements EnumClass<String> {
        PERSON;

        @Override
        public String getId() {
            return name();
        }
    }
}

@JmixEntity
@Entity
class LcOrder { // expect: JmixDataModelLocalizedMessageMissing
    @Id
    private UUID id;
}

/** A mapped superclass has messages for its attributes only. */
@JmixEntity
@jakarta.persistence.MappedSuperclass
class LcBase {
    @Id
    private UUID id;

    private String code; // expect: JmixDataModelLocalizedMessageMissing
}

@JmixEntity
class LcDto {
    private String value; // expect: JmixDataModelLocalizedMessageMissing
}

@JmixEntity(annotatedPropertiesOnly = true)
class LcAnnotated {
    private String hidden;

    @JmixProperty
    private String shown; // expect: JmixDataModelLocalizedMessageMissing
}

enum LcStatus implements EnumClass<String> {
    ACTIVE,
    CLOSED; // expect: JmixDataModelLocalizedMessageMissing

    @Override
    public String getId() {
        return name();
    }
}

/** Not a Jmix enum. */
enum LcPlain {
    VALUE
}
