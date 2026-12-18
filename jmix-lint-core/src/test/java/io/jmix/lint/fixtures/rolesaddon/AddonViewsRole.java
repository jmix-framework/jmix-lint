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
