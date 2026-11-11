package io.jmix.lint.fixtures.unlink

import io.jmix.core.DeletePolicy
import io.jmix.core.entity.annotation.OnDelete
import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import java.util.UUID

@JmixEntity
@Entity
open class UnlinkLineKt {
    @Id
    var id: UUID? = null

    @OnDelete(DeletePolicy.UNLINK)
    @JoinColumn(name = "ORDER_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY)
    var order: UnlinkLineKt? = null // expect: JmixMandatoryAttributeUnlinkPolicy
}
