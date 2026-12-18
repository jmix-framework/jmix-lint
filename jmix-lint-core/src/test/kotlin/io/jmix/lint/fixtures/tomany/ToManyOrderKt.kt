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

package io.jmix.lint.fixtures.tomany

import io.jmix.core.metamodel.annotation.JmixEntity
import io.jmix.eclipselink.lazyloading.NotInstantiatedList
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.ManyToMany
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.Table

@JmixEntity
@Entity(name = "tm_OrderKt")
@Table(name = "TM_ORDER_KT")
open class ToManyOrderKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null

    @OneToMany(mappedBy = "order")
    var lines: MutableList<ToManyLineKt> = mutableListOf() // expect: JmixToManyCollectionInitialization

    @ManyToMany
    var tags: MutableSet<ToManyLineKt> = HashSet() // expect: JmixToManyCollectionInitialization

    @OneToMany(mappedBy = "order")
    var listed: List<ToManyLineKt> = listOf() // expect: JmixToManyCollectionInitialization

    @OneToMany(mappedBy = "order")
    var lazy: MutableList<ToManyLineKt> = NotInstantiatedList()

    @OneToMany(mappedBy = "order")
    var plain: MutableList<ToManyLineKt>? = null

    // The value comes from one of two branches: not a call to report
    @OneToMany(mappedBy = "order")
    var conditional: MutableList<ToManyLineKt>? = if (System.currentTimeMillis() > 0) null else ArrayList()

    @OneToMany(mappedBy = "order")
    var assigned: MutableList<ToManyLineKt>? = null

    init {
        assigned = ArrayList()
    }
}

@JmixEntity
@Entity(name = "tm_LineKt")
@Table(name = "TM_LINE_KT")
open class ToManyLineKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null

    @ManyToOne
    var order: ToManyOrderKt? = null
}
