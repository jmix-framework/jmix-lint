package io.jmix.lint.fixtures.mappedsuper

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Id
import jakarta.persistence.MappedSuperclass
import java.util.UUID

@JmixEntity
@MappedSuperclass
open class OrphanBaseKt { // expect: JmixMappedSuperclassEntityWithoutInheritors
    @Id
    var id: UUID? = null
}
