package io.jmix.lint.fixtures.equals

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Entity
import jakarta.persistence.Id
import java.util.UUID

@JmixEntity
@Entity
open class EqualsEntityKt {
    @Id
    var id: UUID? = null

    override fun equals(other: Any?): Boolean = this === other // expect: JmixManualEqualsHashcodeListener

    override fun hashCode(): Int = 1 // expect: JmixManualEqualsHashcodeListener
}
