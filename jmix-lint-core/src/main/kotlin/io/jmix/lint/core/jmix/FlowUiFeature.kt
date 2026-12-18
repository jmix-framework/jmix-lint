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

package io.jmix.lint.core.jmix

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.bytecode.ProjectClasses

/**
 * Features of Flow UI that some checks depend on, told by the bytecode of the project's `jmix-flowui`; without it on
 * the classpath (no `View`) the latest version is assumed. Before a feature Jmix ignores the XML that uses it, so the
 * checks of that XML report an `INFO` then.
 */
internal enum class FlowUiFeature(val since: String, private val test: (ProjectClasses) -> Boolean) {

    /** Tabs that Jmix loads when they are opened (`lazy="true"`): `TabSheetLoader.LazyTabLoader`. */
    LAZY_TABS("2.3", { it.find(LAZY_TAB_LOADER) != null }),

    /**
     * Data components that the host of a fragment provides (`provided="true"`), "Host data holder is null" outside a
     * fragment: `DataComponentsLoaderSupport.checkProvided`.
     */
    PROVIDED_DATA_COMPONENTS("2.3", { classes ->
        classes.find(DATA_COMPONENTS_LOADER_SUPPORT)?.stringConstants?.contains(HOST_DATA_HOLDER_IS_NULL) == true
    }),

    /** `<icon>` elements in menus: `MenuConfig` loads them with `IconLoaderSupport`. */
    MENU_ICON_ELEMENTS("2.8", { it.find(MENU_CONFIG)?.referencedClassNames?.contains(ICON_LOADER_SUPPORT) == true });

    fun isIn(context: LintContext): Boolean = context.classes.find(FlowUi.VIEW) == null || test(context.classes)

    private companion object {
        const val LAZY_TAB_LOADER = "io.jmix.flowui.xml.layout.loader.container.TabSheetLoader\$LazyTabLoader"
        const val DATA_COMPONENTS_LOADER_SUPPORT = "io.jmix.flowui.xml.layout.support.DataComponentsLoaderSupport"
        const val HOST_DATA_HOLDER_IS_NULL = "Host data holder is null"
        const val MENU_CONFIG = "io.jmix.flowui.menu.MenuConfig"
        const val ICON_LOADER_SUPPORT = "io.jmix.flowui.xml.layout.support.IconLoaderSupport"
    }
}
