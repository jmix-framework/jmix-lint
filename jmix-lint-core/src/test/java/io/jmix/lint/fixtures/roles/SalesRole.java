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

package io.jmix.lint.fixtures.roles;

import io.jmix.flowui.view.ViewController;
import io.jmix.security.model.EntityAttributePolicyAction;
import io.jmix.security.role.annotation.EntityAttributePolicy;
import io.jmix.security.role.annotation.ResourceRole;
import io.jmix.security.role.annotation.SpecificPolicy;
import io.jmix.securityflowui.role.annotation.MenuPolicy;
import io.jmix.securityflowui.role.annotation.ViewPolicy;

@ResourceRole(name = "Sales", code = "sales")
interface SalesRole {

    @EntityAttributePolicy(entityClass = RoleCustomer.class, attributes = {"name", "email"}, action = EntityAttributePolicyAction.VIEW) // expect: JmixDesignTimeRoleEntityAttributePolicy
    @EntityAttributePolicy(entityClass = RoleCustomer.class, attributes = "name", action = EntityAttributePolicyAction.MODIFY)
    @EntityAttributePolicy(entityClass = RoleOrder.class, attributes = "number", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = RoleOrder.class, attributes = "total", action = EntityAttributePolicyAction.MODIFY)
    void customer();

    @EntityAttributePolicy(entityClass = RoleOrder.class, attributes = {"*", "number"}, action = EntityAttributePolicyAction.VIEW) // expect: JmixDesignTimeRoleExcessPermission
    void order();

    @MenuPolicy(menuIds = {"*", "rl_Customer.list"}) // expect: JmixDesignTimeRoleExcessPermission
    @ViewPolicy(viewIds = {"*", "rl_Customer.list"}) // expect: JmixDesignTimeRoleExcessPermission
    void screens();

    @SpecificPolicy(resources = {"ui.loginToUi", "*"}) // expect: JmixDesignTimeRoleExcessPermission
    void specific();

    @SpecificPolicy(resources = "*")
    void allSpecific();
}

/** Menu items whose views the role doesn't grant. */
@ResourceRole(name = "Menu", code = "menu")
interface MenuRole {

    @MenuPolicy(menuIds = {"rl_Customer.list", "rl_orders", "rl_Product.list", "rl_unknown"})
    @ViewPolicy(viewIds = "rl_Customer.list") // expect: JmixDesignTimeRoleScreenPolicy expect: JmixDesignTimeRoleScreenPolicy
    void screens();
}

/** The views granted by the role it extends count. */
@ResourceRole(name = "Extended", code = "extended")
interface ExtendedRole extends MenuRole {

    @MenuPolicy(menuIds = {"rl_Customer.list", "rl_orders"})
    @ViewPolicy(viewIds = "rl_Order.list")
    void moreScreens();
}

/** A wildcard grants every view. */
@ResourceRole(name = "All views", code = "all-views")
interface AllViewsRole {

    @MenuPolicy(menuIds = "rl_orders")
    @ViewPolicy(viewIds = "*")
    void screens();
}

/** Views granted by class count by the ids of their controllers. */
@ResourceRole(name = "By class", code = "by-class")
interface ByClassRole {

    @MenuPolicy(menuIds = {"rl_Customer.list", "rl_orders", "rl_Product.list"})
    @ViewPolicy(viewClasses = {RoleCustomerListView.class, RoleOrderListView.class}) // expect: JmixDesignTimeRoleScreenPolicy
    void screens();
}

/** A view without an id is known by its class name, a nested one with its outer class. */
@ResourceRole(name = "Inferred", code = "inferred")
interface InferredRole {

    @MenuPolicy(menuIds = {"RoleInferredView", "RoleViews$Nested"})
    @ViewPolicy(viewClasses = {RoleInferredView.class, RoleViews.Nested.class})
    void screens();
}

/** When a view controller has both, its id is the value, as in Jmix. */
@ResourceRole(name = "Value first", code = "value-first")
interface ValueFirstRole {

    @MenuPolicy(menuIds = {"rl_Value.list", "rl_Id.list"})
    @ViewPolicy(viewClasses = RoleBothIdsView.class) // expect: JmixDesignTimeRoleScreenPolicy
    void screens();
}

@ViewController("rl_Customer.list")
class RoleCustomerListView {
}

@ViewController
class RoleInferredView {
}

class RoleViews {

    @ViewController
    static class Nested {
    }
}

@ViewController(value = "rl_Value.list", id = "rl_Id.list")
class RoleBothIdsView {
}

@ViewController(id = "rl_Order.list")
class RoleOrderListView {
}

class RoleCustomer {
}

class RoleOrder {
}
