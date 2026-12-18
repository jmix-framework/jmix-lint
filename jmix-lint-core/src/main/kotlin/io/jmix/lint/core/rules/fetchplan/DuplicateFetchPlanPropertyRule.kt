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

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.FETCH_PLAN
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.NAME
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.PROPERTY

class DuplicateFetchPlanPropertyRule : Rule {

    override val info = RuleInfo(
        id = "JmixDuplicateFetchPlanProperty",
        name = "Duplicate fetch plan property",
        description = "Reports properties declared more than once in the same fetch plan or nested property of a " +
            "fetch plan configuration file.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> =
        FetchPlanConfigs.of(context).flatMap { document ->
            (sequenceOf(document.root) + document.root.descendants())
                .filter { isFetchPlanOrNestedProperty(it) }
                .flatMap { parent ->
                    parent.children
                        .filter { it.hasAttribute(NAME) }
                        .groupBy { it.attribute(NAME) }
                        .filterValues { it.size > 1 }
                        .flatMap { (name, properties) ->
                            properties.map {
                                finding(
                                    "Property \"$name\" is declared more than once",
                                    context.locate(document.file, it, NAME),
                                    "${document.file.resourcePath}#$name@${it.line}",
                                )
                            }
                        }
                }
                .toList()
        }

    private fun isFetchPlanOrNestedProperty(element: XmlElement): Boolean {
        var current: XmlElement? = element
        while (current != null) {
            if (current.name == FETCH_PLAN) return true
            if (current.name != PROPERTY) return false
            current = current.parent
        }
        return false
    }
}
