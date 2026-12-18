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

package io.jmix.lint.fixtures.cpapp;

import io.jmix.security.role.annotation.ResourceRole;
import io.jmix.securityflowui.role.annotation.MenuPolicy;
import io.jmix.securityflowui.role.annotation.ViewPolicy;

// The code of a role of another module of the build
@ResourceRole(name = "Manager", code = "cpm-manager") // expect: JmixDesignTimeRoleDuplicatedCode
interface CaManagerRole {
}

// The name of an add-on role
@ResourceRole(name = "Library auditor", code = "ca-auditor") // expect: JmixDesignTimeRoleDuplicatedName
interface CaAuditorRole {
}

@ResourceRole(name = "User", code = "ca-user")
interface CaUserRole {

    // A view item, a submenu, a bean item without an id, a template view's item and its parent menu
    @MenuPolicy(menuIds = {"ca_orders", "ca_main", "caBean#run", "ca_Invoice.list", "ca_reports", "*"})
    void menus();

    // A view item whose view doesn't exist
    @MenuPolicy(menuIds = "ca_Ghost.list") // expect: JmixDesignTimeRoleAbsentScreenInspection
    void ghost();

    @MenuPolicy(menuIds = "ca_nothing") // expect: JmixDesignTimeRoleAbsentScreenInspection
    void nothing();

    // Views of the module, of an add-on and of a template, fragments of another module and of an add-on, and a view
    // whose id Jmix infers from its class
    @ViewPolicy(viewIds = {"ca_Order.list", "cpl_Product.list", "ca_Invoice.list", "CmContactFragment", "ClAddressFragment", "CaInferredView", "*"})
    void views();

    @ViewPolicy(viewIds = "ca_Missing.list") // expect: JmixDesignTimeRoleAbsentScreenInspection
    void missing();
}
