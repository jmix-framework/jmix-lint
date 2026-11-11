package io.jmix.lint.fixtures.idmissing

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@JmixEntity
@Entity
@Table(name = "NO_ID_KT")
open class NoIdEntityKt { // expect: JmixEntityIdMissing
    @Column(name = "NAME")
    var name: String? = null
}

@JmixEntity
@Entity
open class WithIdEntityKt {
    @Id
    @Column(name = "ID")
    var id: UUID? = null
}
