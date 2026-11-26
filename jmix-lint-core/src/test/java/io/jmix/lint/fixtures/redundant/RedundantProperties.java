package io.jmix.lint.fixtures.redundant;

import io.jmix.core.entity.annotation.JmixId;
import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.JmixProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@JmixEntity
class RedundantDto {
    @JmixId
    private String id;

    @JmixProperty
    private String name; // expect: JmixRedundantAnnotation

    @JmixProperty(mandatory = true)
    private String code;

    private String note;
}

@JmixEntity(annotatedPropertiesOnly = true)
class AnnotatedOnlyDto {
    @JmixId
    private String id;

    @JmixProperty
    private String name;
}

@JmixEntity
@Entity(name = "rdn_Stored")
@Table(name = "RDN_STORED")
class StoredEntity {
    @Id
    @Column(name = "ID")
    private Long id;

    @JmixProperty
    private transient String computed;
}
