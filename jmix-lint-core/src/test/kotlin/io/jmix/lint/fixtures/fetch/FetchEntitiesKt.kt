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

package io.jmix.lint.fixtures.fetch

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Basic
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import java.util.UUID

@JmixEntity
@Entity
open class FetchNodeKt {
    @Id
    var id: UUID? = null

    @Basic(fetch = FetchType.LAZY)
    @Column(name = "NOTE")
    var note: String? = null // expect: JmixFetchEntityAttribute

    @ManyToOne
    @JoinColumn(name = "OWNER_ID")
    var owner: FetchNodeKt? = null // expect: JmixFetchEntityAttribute

    @OneToMany(mappedBy = "parent", fetch = FetchType.EAGER)
    var children: MutableList<FetchNodeKt> = mutableListOf() // expect: JmixFetchEntityAttribute

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "PARENT_ID")
    var parent: FetchNodeKt? = null
}
