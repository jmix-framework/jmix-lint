package io.jmix.lint.fixtures.enumclass

import io.jmix.core.metamodel.annotation.JmixEntity
import io.jmix.core.metamodel.datatype.EnumClass
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import java.util.UUID

enum class PriorityKt(private val code: Int) : EnumClass<Int> {
    LOW(1),
    HIGH(2);

    override fun getId(): Int = code
}

@JmixEntity
@Entity
open class EnumTaskKt {
    @Id
    var id: UUID? = null

    @Column(name = "PRIORITY")
    var priority: PriorityKt? = null // expect: JmixDeclaringEnumClass

    @Column(name = "PRIORITY_ID")
    var priorityId: Int? = null
}
