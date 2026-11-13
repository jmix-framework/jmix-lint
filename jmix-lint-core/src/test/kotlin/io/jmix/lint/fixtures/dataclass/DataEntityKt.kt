package io.jmix.lint.fixtures.dataclass

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id

/**
 * Kotlin generates equals(), hashCode(), toString() and copy() without line numbers. Neither rule reports
 * them, raw or enhanced (see RuleFixtures.enhance): the developer didn't write them.
 */
@JmixEntity
@Entity
data class DataEntityKt(
    @Id
    @Column(name = "ID")
    var id: Long? = null,

    @Column(name = "NAME")
    var name: String? = null,
)
