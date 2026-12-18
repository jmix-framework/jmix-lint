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

package io.jmix.lint.core.rules.security

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Security
import io.jmix.lint.core.jmix.allPolicyAnnotations
import io.jmix.lint.core.jmix.inferredViewId
import io.jmix.lint.core.jmix.isResourceRole
import io.jmix.lint.core.jmix.policyAnnotations
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.menu.MenuConfigs

/**
 * Port of Studio's `DesignTimeRoleScreenPolicyInspection`: a menu item that a role's `@MenuPolicy` grants
 * opens a view that its `@ViewPolicy` annotations, including those of the roles it extends, don't grant,
 * by id or by class.
 * Menu items are looked up in the menu configuration files of the module and of the Jmix modules on its
 * classpath (add-ons), as Studio does; an item that isn't found there is skipped.
 */
class DesignTimeRoleScreenPolicyRule : Rule {

    override val info = RuleInfo(
        id = "JmixDesignTimeRoleScreenPolicy",
        name = "Invalid view policy in a resource role",
        description = "Reports a view menu item granted by @MenuPolicy of a resource role whose view the role " +
            "doesn't grant with @ViewPolicy, its own or inherited.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val menuItems by lazy { viewMenuItems(context) }
        return context.classes.projectClasses.filter { it.isResourceRole }.flatMap { role ->
            val menuAnnotations = role.policyAnnotations(Security.MENU_POLICY)
            if (menuAnnotations.isEmpty()) return@flatMap emptyList()
            val viewAnnotations = context.classes.allPolicyAnnotations(role, Security.VIEW_POLICY)
            val viewIds = viewAnnotations.flatMap { it.values("viewIds") } +
                viewAnnotations.flatMap { it.annotation.classNames("viewClasses") }.mapNotNull { context.classes.find(it)?.inferredViewId }
            if ("*" in viewIds) return@flatMap emptyList()
            menuAnnotations.flatMap { it.values("menuIds") }.mapNotNull { menuId ->
                val item = menuItems.firstOrNull { it.id == menuId || it.viewId == menuId } ?: return@mapNotNull null
                val viewId = item.viewId ?: menuId
                if (viewId in viewIds) return@mapNotNull null
                val anchor = viewAnnotations.firstOrNull { it.method.declaringClass.name == role.name } ?: menuAnnotations.first()
                // Jmix shows a menu item only if the user may open its view
                finding(
                    "View $menuId contained in @MenuPolicy must be in @ViewPolicy.",
                    context.locateAnnotation(anchor.method, anchor.typeName, anchor.index),
                    "${role.displayName}@menu:$menuId",
                    hint = "Add `\"$viewId\"` to `viewIds` of @ViewPolicy, or the menu item is hidden from users of the role.",
                )
            }
        }
    }

    /**
     * View items of the module's menu configurations and of the add-ons' (Studio's `isScreen`): neither
     * submenus nor bean items.
     */
    private fun viewMenuItems(context: LintContext): List<MenuItem> =
        MenuConfigs.withLibraries(context).flatMap { root ->
            root.descendants()
                .filter { it.name == "item" && isViewItem(it) }
                .map { MenuItem(it.attribute("id")?.takeIf(String::isNotBlank), it.attribute("view")?.takeIf(String::isNotBlank)) }
        }

    private fun isViewItem(item: XmlElement): Boolean = !item.hasAttribute("bean") && !item.hasAttribute("beanMethod")

    private class MenuItem(val id: String?, val viewId: String?)
}
