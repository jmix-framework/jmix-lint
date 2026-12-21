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

package io.jmix.lint.core.rules.menu

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.resource.XmlElement

class DuplicatedMenuItemRule : Rule {

    override val info = RuleInfo(
        id = "JmixDuplicatedMenuItem",
        name = "Duplicated menu item",
        description = "Reports menu items that appear more than once in a menu configuration: the same id, the " +
            "same view, or the same bean method.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> =
        MenuConfigs.of(context).flatMap { document ->
            document.root.descendants()
                .filter { it.name in ITEM_ELEMENTS }
                .mapNotNull { item -> identifier(item)?.let { it to item } }
                .groupBy({ it.first }, { it.second })
                .filterValues { it.size > 1 }
                .flatMap { (identifier, items) ->
                    val merged = items.all { it.name == MENU } && items.map(::idPath).distinct().size == 1
                    items.map { item ->
                        val others = items.filter { it !== item }.joinToString(", ") { it.line.toString() }
                        finding(
                            "Menu already contains menu item $identifier",
                            context.locate(document.file, item, PROBLEM_ATTRIBUTES.firstOrNull(item::hasAttribute)),
                            "${document.file.resourcePath}#$identifier",
                            // Jmix merges menus with one path of ids; the menu component rejects other items with
                            // one id: "Menu item with id ... already exists", when the main view opens
                            if (merged) Severity.WARNING else Severity.ERROR,
                            if (merged) {
                                "Jmix merges it with the menu at line $others: declare its items in one of them."
                            } else {
                                "Also at line $others. An item's id is its `id` attribute, else its `view` attribute, else `bean#beanMethod`."
                            },
                        )
                    }
                }
        }

    /** The ids of the menus around the element, as Jmix merges menus by them (`MenuConfig.getItemIdPath`). */
    private fun idPath(element: XmlElement): List<String?> =
        generateSequence(element.parent) { it.parent }.filter { it.name == MENU }.map { it.attribute("id") }.toList()

    /** What Studio identifies an item by. Items without an identifier aren't compared. */
    private fun identifier(item: XmlElement): String? {
        item.attribute("id")?.takeIf { it.isNotBlank() }?.let { return it }
        item.attribute("view")?.takeIf { it.isNotBlank() }?.let { return it }
        item.attribute("bean")?.takeIf { it.isNotBlank() }?.let { return "$it#${item.attribute("beanMethod").orEmpty()}" }
        return null
    }

    private companion object {
        const val MENU = "menu"
        val ITEM_ELEMENTS = setOf(MENU, "item")
        val PROBLEM_ATTRIBUTES = listOf("id", "view", "class", "bean", "beanMethod")
    }
}
