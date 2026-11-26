package io.jmix.lint.fixtures.instancecycle

import io.jmix.core.metamodel.annotation.DependsOnProperties
import io.jmix.core.metamodel.annotation.InstanceName
import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.ManyToOne

@JmixEntity
@Entity(name = "ic_TreeNodeKt")
open class TreeNodeKt {
    @Id
    var id: Long? = null

    @InstanceName // expect: JmixInstanceNameCyclicReferences
    @ManyToOne(fetch = FetchType.LAZY)
    var parent: TreeNodeKt? = null
}

@JmixEntity
@Entity(name = "ic_LeafKt")
open class LeafKt {
    @Id
    var id: Long? = null

    var name: String? = null

    @ManyToOne(fetch = FetchType.LAZY)
    var node: TreeNodeKt? = null

    @InstanceName
    @DependsOnProperties("name") // no cycle: only the name
    fun getCaption(): String = name.orEmpty()

    @DependsOnProperties("node")
    fun getNodeCaption(): String = ""
}
