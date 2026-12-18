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

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.resource.ModuleConfigs
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement

/**
 * Menu configuration files (`menu.xml`), recognized by their root element.
 * Each file is checked on its own; Studio also merges the files listed in `jmix.ui.menu-config`.
 */
internal object MenuConfigs {
    const val ROOT = "menu-config"

    private const val MENU_CONFIG_PROPERTY = "jmix.ui.menu-config"

    fun of(context: LintContext): List<XmlDocument> = context.resources.xmlDocuments(ROOT)

    /** Root elements of the module's menu configuration files and of those of the add-ons ([ofLibraries]). */
    fun withLibraries(context: LintContext): List<XmlElement> = of(context).map { it.root } + ofLibraries(context)

    /**
     * Root elements of the menu configuration files of the Jmix modules on the classpath (add-ons) and of the
     * modules of the build that the module depends on, which name them in `jmix.ui.menu-config` of their
     * `module.properties`, as Studio's `CommonMenuLoader` finds them ([ModuleConfigs]).
     */
    fun ofLibraries(context: LintContext): List<XmlElement> = context.moduleConfigs.files(MENU_CONFIG_PROPERTY, ROOT)
}
