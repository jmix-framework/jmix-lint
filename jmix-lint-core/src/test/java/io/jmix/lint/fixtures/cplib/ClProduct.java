package io.jmix.lint.fixtures.cplib;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** An add-on entity: the tests put the cplib classes in a jar on the classpath of the cpapp module. */
@JmixEntity(name = "cpl_Product")
@Entity(name = "cpl_Product")
@Table(name = "CPL_PRODUCT")
public class ClProduct {
    @Id
    UUID id;
}
