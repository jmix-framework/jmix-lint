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

package io.jmix.lint.fixtures.roles

import io.jmix.security.model.EntityAttributePolicyAction
import io.jmix.security.role.annotation.EntityAttributePolicy
import io.jmix.security.role.annotation.ResourceRole
import io.jmix.securityflowui.role.annotation.MenuPolicy
import io.jmix.securityflowui.role.annotation.ViewPolicy

@ResourceRole(name = "Sales Kt", code = "sales-kt")
interface SalesRoleKt {

    @EntityAttributePolicy(entityClass = RoleCustomer::class, attributes = ["name"], action = EntityAttributePolicyAction.MODIFY)
    @EntityAttributePolicy(entityClass = RoleCustomer::class, attributes = ["name"], action = EntityAttributePolicyAction.VIEW) // expect: JmixDesignTimeRoleEntityAttributePolicy
    fun customer()

    @MenuPolicy(menuIds = ["rl_orders", "*"]) // expect: JmixDesignTimeRoleExcessPermission
    @ViewPolicy(viewIds = ["rl_Customer.list"]) // expect: JmixDesignTimeRoleScreenPolicy
    fun screens()
}

/** The view of the menu item is granted by its class. */
@ResourceRole(name = "By class Kt", code = "by-class-kt")
interface ByClassRoleKt {

    @MenuPolicy(menuIds = ["rl_orders"])
    @ViewPolicy(viewClasses = [RoleOrderListView::class])
    fun screens()
}
