package io.jmix.lint.core.rules.menu

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.resource.XmlDocument

/**
 * Menu configuration files (`menu.xml`), recognized by their root element, for Flow UI and Classic UI.
 * Each file is checked on its own; Studio also merges the files listed in `jmix.ui.menu-config`.
 */
internal object MenuConfigs {
    const val ROOT = "menu-config"

    fun of(context: LintContext): List<XmlDocument> = context.resources.xmlDocuments(ROOT)
}
