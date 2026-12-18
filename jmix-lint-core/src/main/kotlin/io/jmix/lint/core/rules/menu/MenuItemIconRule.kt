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
import io.jmix.lint.core.jmix.FlowUiFeature

/**
 * Port of Studio's `MenuItemIconInspection`: an `<icon>` element of a menu without exactly one child icon, which
 * `IconLoaderSupport` fails to load, or whose child has an empty `icon` attribute, which loads no icon. Before Jmix
 * 2.8 `MenuConfig` ignores `<icon>` elements: an `INFO` then ([FlowUiFeature.MENU_ICON_ELEMENTS]).
 */
class MenuItemIconRule : Rule {

    override val info = RuleInfo(
        id = "JmixMenuItemIcon",
        name = "Menu item icon",
        description = "Reports an <icon> element of a menu item that doesn't have exactly one child icon, or whose " +
            "child icon has an empty icon attribute.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val loaded = FlowUiFeature.MENU_ICON_ELEMENTS.isIn(context)
        return MenuConfigs.of(context).flatMap { document ->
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
                            if (loaded) info.defaultSeverity else Severity.INFO,
                            if (loaded) null else IGNORED,
                        )
                        // Jmix loads no icon then; an <icon> without one child throws
                        child.hasAttribute(ICON) && child.attribute(ICON).isNullOrBlank() -> finding(
                            "Icon attribute can not be empty",
                            context.locate(document.file, child, ICON),
                            target,
                            if (loaded) Severity.WARNING else Severity.INFO,
                            if (loaded) null else IGNORED,
                        )
                        else -> null
                    }
                }
                .toList()
        }
    }

    private companion object {
        const val ICON = "icon"
        val IGNORED = "This Jmix ignores `<icon>` elements in the menu, which Jmix ${FlowUiFeature.MENU_ICON_ELEMENTS.since} " +
            "added: give the item an `icon` attribute instead."
    }
}
