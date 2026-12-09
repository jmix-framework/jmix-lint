package io.jmix.lint.core.rules.menu

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding

class MenuItemIconRule : Rule {

    override val info = RuleInfo(
        id = "JmixMenuItemIcon",
        name = "Menu item icon",
        description = "Reports an <icon> element of a menu item that doesn't have exactly one child icon, or whose " +
            "child icon has an empty icon attribute.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> =
        MenuConfigs.of(context).flatMap { document ->
            document.root.descendants()
                .filter { it.name == ICON && !it.hasAttribute(ICON) }
                .mapNotNull { icon ->
                    val target = "${document.file.resourcePath}#icon@${icon.line}"
                    val child = icon.children.singleOrNull()
                    when {
                        child == null -> finding(
                            "<${icon.name}> tag should have exactly one subtag",
                            context.locate(document.file, icon),
                            target,
                        )
                        // Jmix loads no icon then; an <icon> without one child throws
                        child.hasAttribute(ICON) && child.attribute(ICON).isNullOrBlank() -> finding(
                            "Icon attribute can not be empty",
                            context.locate(document.file, child, ICON),
                            target,
                            Severity.WARNING,
                        )
                        else -> null
                    }
                }
                .toList()
        }

    private companion object {
        const val ICON = "icon"
    }
}
