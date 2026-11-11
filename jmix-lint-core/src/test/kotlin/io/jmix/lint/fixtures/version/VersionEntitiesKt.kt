package io.jmix.lint.fixtures.version

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Version
import java.util.UUID

@JmixEntity
@Entity
open class TwoVersionsKt {
    @Id
    var id: UUID? = null

    @Version
    @Column(name = "VERSION")
    var version: Int? = null

    @Version
    @Column(name = "SECOND_VERSION")
    var secondVersion: Int? = null // expect: JmixDuplicatedVersionAnnotation
}
