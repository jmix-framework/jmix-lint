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

package io.jmix.lint.fixtures.uniqueindex

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table

@JmixEntity
@Entity(name = "uix_OrderKt")
@Table(
    name = "UIX_ORDER_KT",
    indexes = [Index(name = "IDX_UIX_ORDER_KT_CUSTOMER", columnList = "CUSTOMER_ID")], // expect: JmixEntityUniqueColumnIndex
)
open class IndexedOrderKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null

    @JoinColumn(name = "CUSTOMER_ID", unique = true)
    @ManyToOne(fetch = FetchType.LAZY)
    var customer: IndexedCustomerKt? = null // expect: JmixEntityUniqueColumnIndex
}

@JmixEntity
@Entity(name = "uix_CustomerKt")
@Table(name = "UIX_CUSTOMER_KT")
open class IndexedCustomerKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null
}
