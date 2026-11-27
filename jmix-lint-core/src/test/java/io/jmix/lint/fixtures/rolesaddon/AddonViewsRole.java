package io.jmix.lint.fixtures.rolesaddon;

import io.jmix.security.role.annotation.ResourceRole;
import io.jmix.securityflowui.role.annotation.MenuPolicy;
import io.jmix.securityflowui.role.annotation.ViewPolicy;

/**
 * Menu items of add-ons: the test puts a jar and a directory on the classpath whose {@code module.properties}
 * name their menus in {@code jmix.ui.menu-config}.
 */
@ResourceRole(name = "Add-on views", code = "addon-views")
interface AddonViewsRole {

    @MenuPolicy(menuIds = {"addon_Thing.list", "addon_Other.list", "addon_granted", "addon_unknown"})
    @ViewPolicy(viewIds = "addon_Granted.list") // expect: JmixDesignTimeRoleScreenPolicy expect: JmixDesignTimeRoleScreenPolicy
    void screens();
}
