package io.jmix.lint.fixtures.localization

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Entity
import jakarta.persistence.Id
import java.util.UUID

@JmixEntity
@Entity
open class LcItemKt {
    @Id
    var id: UUID? = null

    var title: String? = null // expect: JmixDataModelLocalizedMessageMissing

    // A final field isn't an attribute for Studio
    val code: String = ""
}
