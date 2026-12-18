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

package io.jmix.lint.core.rules.fetchplan

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement

/**
 * Fetch plan configuration files (`fetch-plans.xml`), recognized by their root element. Studio only checks
 * the files listed in `jmix.core.fetch-plans-config`; other `<fetchPlans>` files aren't loaded at runtime.
 */
internal object FetchPlanConfigs {
    const val ROOT = "fetchPlans"
    const val FETCH_PLAN = "fetchPlan"
    const val PROPERTY = "property"
    const val NAME = "name"
    const val CLASS = "class"
    const val ENTITY = "entity"
    const val EXTENDS = "extends"

    /** The fetch plan of a reference property, e.g. `<property name="customer" fetchPlan="_base">`. */
    const val PROPERTY_FETCH_PLAN = "fetchPlan"

    fun of(context: LintContext): List<XmlDocument> = context.resources.xmlDocuments(ROOT)

    /**
     * Root elements of the fetch plan configuration files of the add-ons and of the modules of the build that the
     * module depends on, which name them in `jmix.core.fetch-plans-config` of their `module.properties`, as Jmix's
     * `FetchPlanRepositoryImpl` reads them. The module's fetch plans may extend them; nothing is reported in them.
     */
    fun ofLibraries(context: LintContext): List<XmlElement> = context.moduleConfigs.files(CONFIG_PROPERTY, ROOT)

    private const val CONFIG_PROPERTY = "jmix.core.fetch-plans-config"

    /** All `<fetchPlan>` elements of the file. */
    fun fetchPlans(document: XmlDocument): List<XmlElement> =
        (sequenceOf(document.root) + document.root.descendants()).filter { it.name == FETCH_PLAN }.toList()

    /** The `<property>` elements directly inside a fetch plan or property. */
    fun properties(element: XmlElement): List<XmlElement> = element.children.filter { it.name == PROPERTY }
}
