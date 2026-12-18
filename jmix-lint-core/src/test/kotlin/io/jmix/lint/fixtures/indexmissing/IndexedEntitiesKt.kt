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

package io.jmix.lint.fixtures.indexmissing

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table

@JmixEntity
@Entity(name = "im_OrderKt")
@Table(
    name = "IM_ORDER_KT",
    indexes = [
        Index(name = "IDX_IM_ORDER_KT_NOTE", columnList = "NOTE"),
        Index(name = "IDX_IM_ORDER_KT_CUSTOMER", columnList = "CUSTOMER_ID"),
        Index(name = "IDX_IM_ORDER_KT_MISSING", columnList = "MISSING_KT"), // expect: JmixIndexOfMissingColumn
    ],
)
open class IndexedOrderKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null

    var note: String? = null

    @ManyToOne(fetch = FetchType.LAZY)
    var customer: IndexedCustomerKt? = null
}

@JmixEntity
@Entity(name = "im_CustomerKt")
@Table(name = "IM_CUSTOMER_KT")
open class IndexedCustomerKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null
}
