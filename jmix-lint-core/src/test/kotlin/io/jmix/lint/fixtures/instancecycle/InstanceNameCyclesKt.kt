/*
 * Copyright 2026 Haulmont.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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
