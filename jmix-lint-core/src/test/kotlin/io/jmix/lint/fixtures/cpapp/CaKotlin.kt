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

package io.jmix.lint.fixtures.cpapp

import com.vaadin.flow.router.Route
import io.jmix.core.entity.annotation.ReplaceEntity
import io.jmix.core.metamodel.annotation.JmixEntity
import io.jmix.core.metamodel.annotation.PropertyDatatype
import io.jmix.flowui.view.StandardView
import io.jmix.flowui.view.ViewController
import io.jmix.lint.fixtures.cpweb.CwSession
import io.jmix.security.role.annotation.ResourceRole
import io.jmix.securityflowui.role.annotation.ViewPolicy
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.math.BigDecimal
import java.util.UUID

@JmixEntity
@Entity(name = "cpl_Product") // expect: JmixUniqueEntityName
@Table(name = "CPM_ORDER") // expect: JmixUniqueTableName
class CaKtProduct {
    @Id
    var id: UUID? = null

    @PropertyDatatype("cpl_money")
    var price: BigDecimal? = null

    @PropertyDatatype("ca_kt_unknown") // expect: JmixUnknownPropertyDatatype
    var discount: BigDecimal? = null
}

@JmixEntity
@Entity
@ReplaceEntity(CwSession::class) // expect: JmixReplaceEntityInSameProject
class CaKtExtSession : CwSession()

@ResourceRole(name = "Kotlin auditor", code = "cpl-auditor") // expect: JmixDesignTimeRoleDuplicatedCode
interface CaKtAuditorRole {

    @ViewPolicy(viewIds = ["ca_Order.list", "cpl_Product.list"])
    fun views()

    @ViewPolicy(viewIds = ["ca_kt_missing"]) // expect: JmixDesignTimeRoleAbsentScreenInspection
    fun missing()
}

@Route("cp-orders")
@ViewController("ca_KtOrder.list")
class CaKtOrderListView : StandardView() // expect: JmixFlowViewController
