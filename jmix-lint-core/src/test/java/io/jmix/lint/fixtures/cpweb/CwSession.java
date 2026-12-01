package io.jmix.lint.fixtures.cpweb;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.util.UUID;

// An entity of an application module of the build (it has CwApplication): the tests put the cpweb classes in a class
// directory on the classpath of the cpapp module.

@JmixEntity
@Entity(name = "cpw_Session")
public class CwSession {
    @Id
    UUID id;
}
