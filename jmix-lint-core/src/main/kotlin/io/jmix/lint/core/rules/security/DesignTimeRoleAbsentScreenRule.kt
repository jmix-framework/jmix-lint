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
import io.jmix.lint.core.Hints
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.PolicyAnnotation
import io.jmix.lint.core.jmix.Security
import io.jmix.lint.core.jmix.inferredViewId
import io.jmix.lint.core.jmix.isResourceRole
import io.jmix.lint.core.jmix.policyAnnotations
import io.jmix.lint.core.jmix.scopeClasses
import io.jmix.lint.core.jmix.scopeSubclasses
import io.jmix.lint.core.jmix.templateViews
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.menu.MenuConfigs

/**
 * Port of Studio's `DesignTimeRoleAbsentScreenInspection`: a resource role's own `@MenuPolicy` naming a menu item
 * that doesn't exist, or a view menu item whose view doesn't exist, and its own `@ViewPolicy` naming a view that
 * doesn't exist. `*` is skipped.
 *
 * Menu items are those of the menu configuration files of the module and of the add-ons on its classpath, and the
 * items Jmix generates for the views of entity templates (`parentMenu`), as in Studio's aggregated menu model; an
 * item is found by its `id`, its `view` or, without either, `bean#beanMethod`. Views are the `@ViewController`
 * classes of the module and its compile classpath, by the id Jmix infers, the fragments there by their simple
 * class name, as Studio's view loader lists them, and the views of `@ListViewTemplate` and `@DetailViewTemplate`.
 */
class DesignTimeRoleAbsentScreenRule : Rule {

    override val info = RuleInfo(
        id = "JmixDesignTimeRoleAbsentScreenInspection",
        name = "Role policy refers to a missing view",
        description = "Reports @MenuPolicy and @ViewPolicy of a resource role that name a menu item or a view that " +
            "the module, the modules it depends on and its add-ons don't have.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val roles = context.classes.projectClasses.filter { it.isResourceRole }
        if (roles.isEmpty()) return emptyList()
        val menu by lazy { Menu(context) }
        val viewIds by lazy { viewIds(context) }
        return roles.flatMap { role ->
            val menuFindings = role.policyAnnotations(Security.MENU_POLICY).flatMap { policy ->
                policy.values(MENU_IDS).filter { it != WILDCARD }.mapNotNull { menuId ->
                    val viewItem = menu.viewItem(menuId)
                    val viewId = viewItem?.let { it.attribute(VIEW)?.takeIf(String::isNotBlank) ?: menuId }
                    when {
                        viewItem == null -> if (menu.exists(menuId)) null else problem(
                            context, policy, "Menu item $menuId does not exist.", menuId,
                            Hints.alternatives(menuId, menu.identifiers(), "menu items"),
                        )
                        viewId != null && viewId !in viewIds -> problem(
                            context, policy, "View $menuId does not exist.", menuId,
                            Hints.alternatives(viewId, viewIds, "view ids"),
                        )
                        else -> null
                    }
                }
            }
            val viewFindings = role.policyAnnotations(Security.VIEW_POLICY).flatMap { policy ->
                policy.values(VIEW_IDS).filter { it != WILDCARD && it !in viewIds }.map { viewId ->
                    problem(context, policy, "View $viewId does not exist.", viewId, Hints.alternatives(viewId, viewIds, "view ids"))
                }
            }
            menuFindings + viewFindings
        }
    }

    private fun problem(context: LintContext, policy: PolicyAnnotation, message: String, id: String, hint: String?): Finding =
        finding(
            message,
            context.locateAnnotation(policy.method, policy.typeName, policy.index),
            "${policy.method.displayName}@${policy.annotation.shortName}:$id",
            hint = hint,
        )

    private fun viewIds(context: LintContext): Set<String> {
        val controllers = context.scopeClasses(FlowUi.VIEW_CONTROLLER).mapNotNull { it.info.inferredViewId }
        val fragments = context.scopeSubclasses(FlowUi.FRAGMENT).map { it.info.simpleName }
        return (controllers + fragments + templateViewsOf(context).map { it.viewId }).toSet()
    }

    private class Menu(context: LintContext) {
        private val elements: List<XmlElement> = MenuConfigs.withLibraries(context)
            .flatMap { it.descendants().toList() }
            .filter { it.name == MENU || it.name == ITEM }
        private val generated: Set<String> = templateViewsOf(context)
            .filter { it.parentMenu != null }
            .flatMap { listOf(it.viewId, it.parentMenu!!) }
            .toSet()

        /** A view item (Studio's `isScreen`): neither a submenu nor a bean item. */
        fun viewItem(menuId: String): XmlElement? = elements.firstOrNull { element ->
            element.name == ITEM && !element.hasAttribute(BEAN) && !element.hasAttribute(BEAN_METHOD) &&
                (element.attribute(ID) == menuId || element.attribute(VIEW) == menuId)
        }

        fun exists(menuId: String): Boolean = menuId in generated || elements.any { menuId in identifiers(it) }

        /** The ids a `@MenuPolicy` may name: of the items and menus, and the views of the items. */
        fun identifiers(): List<String> = (generated + elements.flatMap(::identifiers)).filter { '#' !in it }.distinct()

        private fun identifiers(element: XmlElement): Set<String> {
            val id = element.attribute(ID)?.takeIf(String::isNotBlank)
            val view = element.attribute(VIEW)?.takeIf(String::isNotBlank)
            val bean = element.attribute(BEAN)?.takeIf { id == null && view == null }
                ?.let { "$it#${element.attribute(BEAN_METHOD)?.takeIf(String::isNotEmpty) ?: "?"}" }
            return setOfNotNull(id, view, bean)
        }
    }

    private companion object {
        const val WILDCARD = "*"
        const val MENU_IDS = "menuIds"
        const val VIEW_IDS = "viewIds"
        const val MENU = "menu"
        const val ITEM = "item"
        const val ID = "id"
        const val VIEW = "view"
        const val BEAN = "bean"
        const val BEAN_METHOD = "beanMethod"

        fun templateViewsOf(context: LintContext) =
            (context.scopeClasses(FlowUi.LIST_VIEW_TEMPLATE) + context.scopeClasses(FlowUi.DETAIL_VIEW_TEMPLATE))
                .distinctBy { it.info.name }
                .flatMap { templateViews(it.info) }
    }
}
