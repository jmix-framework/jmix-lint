package io.jmix.lint.fixtures.lombok

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import lombok.Data

/** Lombok processes Java sources only, so a Kotlin entity is never reported. */
@JmixEntity
@Entity(name = "lmb_DataKt")
@Table(name = "LMB_DATA_KT")
@Data
open class DataEntityKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null
}
