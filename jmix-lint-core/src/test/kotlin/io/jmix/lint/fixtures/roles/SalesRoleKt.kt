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
