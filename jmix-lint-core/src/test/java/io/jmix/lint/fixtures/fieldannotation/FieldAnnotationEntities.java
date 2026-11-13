package io.jmix.lint.fixtures.fieldannotation;

import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.JmixProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Transient;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@JmixEntity
@Entity
class PlainFieldEntity {
    private static final long serialVersionUID = 1L;

    @Id
    private UUID id;

    @Column(name = "NAME")
    private String name;

    private String plain; // expect: JmixEntityFieldWithoutAnnotation

    @NotNull
    private String validatedOnly; // expect: JmixEntityFieldWithoutAnnotation

    @Transient
    @JmixProperty
    private String computed;

    private transient Object cache;
}

@JmixEntity
@MappedSuperclass
class PlainFieldBase {
    @Id
    private UUID id;

    private String note; // expect: JmixEntityFieldWithoutAnnotation
}

@JmixEntity
class PlainDto {
    private String plain;
}
