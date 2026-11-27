package io.jmix.lint.fixtures.planrefs

import io.jmix.core.metamodel.annotation.InstanceName
import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.ManyToOne
import java.util.UUID

@JmixEntity
@Entity
open class PrOrderKt {
    @Id
    var id: UUID? = null

    @InstanceName
    var number: String? = null

    var comment: String? = null

    @ManyToOne
    var customer: PrCustomer? = null
}
