package io.jmix.lint.fixtures.instancename

import io.jmix.core.metamodel.annotation.InstanceName
import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import java.util.UUID

@JmixEntity
@Entity
open class NamelessEntityKt { // expect: JmixInstanceName
    @Id
    var id: UUID? = null
}

@JmixEntity
@Entity
open class NamedEntityKt {
    @Id
    var id: UUID? = null

    @InstanceName
    @Column(name = "NAME")
    var name: String? = null
}
