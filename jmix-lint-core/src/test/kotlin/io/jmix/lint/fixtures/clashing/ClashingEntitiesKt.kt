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

package io.jmix.lint.fixtures.clashing

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.MappedSuperclass
import jakarta.persistence.Table

@JmixEntity
@MappedSuperclass
abstract class BaseEntityKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null

    @Column(name = "NAME")
    open var name: String? = null
}

@JmixEntity
@Entity(name = "cl_ChildKt")
@Table(name = "CL_CHILD_KT")
open class ChildEntityKt : BaseEntityKt() {
    @Column(name = "CHILD_NAME")
    override var name: String? = null // expect: ClashingAttributeInspection
}
