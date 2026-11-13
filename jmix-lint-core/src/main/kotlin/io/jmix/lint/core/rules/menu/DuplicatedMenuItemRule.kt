package io.jmix.lint.core.rules.menu

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.resource.XmlElement

class DuplicatedMenuItemRule : Rule {

    override val info = RuleInfo(
        id = "JmixDuplicatedMenuItem",
        name = "Duplicated menu item",
        description = "Reports menu items that appear more than once in a menu configuration: the same id, the " +
            "same view or screen, or the same bean method.",
    )

    override fun check(context: LintContext): List<Finding> =
        MenuConfigs.of(context).flatMap { document ->
            document.root.descendants()
                .filter { it.name in ITEM_ELEMENTS }
                .mapNotNull { item -> identifier(item)?.let { it to item } }
                .groupBy({ it.first }, { it.second })
                .filterValues { it.size > 1 }
                .flatMap { (identifier, items) ->
                    items.map { item ->
                        finding(
                            "Menu already contains menu item $identifier",
                            context.locate(document.file, problemLine(item)),
                            "${document.file.resourcePath}#$identifier",
                        )
                    }
                }
        }

    /** What Studio identifies an item by. Items without an identifier aren't compared. */
    private fun identifier(item: XmlElement): String? {
        item.attribute("id")?.takeIf { it.isNotBlank() }?.let { return it }
        item.attribute("view")?.takeIf { it.isNotBlank() }?.let { return it }
        item.attribute("screen")?.takeIf { it.isNotBlank() }?.let { return it }
        item.attribute("bean")?.takeIf { it.isNotBlank() }?.let { return "$it#${item.attribute("beanMethod").orEmpty()}" }
        return null
    }

    private fun problemLine(item: XmlElement): Int =
        PROBLEM_ATTRIBUTES.firstOrNull { item.hasAttribute(it) }?.let(item::attributeLine) ?: item.line

    private companion object {
        val ITEM_ELEMENTS = setOf("menu", "item")
        val PROBLEM_ATTRIBUTES = listOf("id", "view", "screen", "class", "bean", "beanMethod")
    }
}
