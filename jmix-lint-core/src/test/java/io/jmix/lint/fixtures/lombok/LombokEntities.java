package io.jmix.lint.fixtures.lombok;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

@JmixEntity
@Entity(name = "lmb_Data")
@Table(name = "LMB_DATA")
@Data // expect: LombokDataInspection
class DataEntity {
    @Id
    @Column(name = "ID")
    private Long id;
}

@JmixEntity
@Entity(name = "lmb_Equals")
@Table(name = "LMB_EQUALS")
@lombok.EqualsAndHashCode(callSuper = false) // expect: LombokEqualsAndHashCodeInspection
class EqualsEntity {
    @Id
    @Column(name = "ID")
    private Long id;
}

@JmixEntity
@Embeddable
@Data
class DataEmbeddable {
    @Column(name = "STREET")
    private String street;
}

@Data
class PlainData {
    private String value;
}
