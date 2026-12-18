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
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.NAME

class FetchPlanNameAttributeRule : Rule {

    override val info = RuleInfo(
        id = "JmixFetchPlanNameAttribute",
        name = "Required \"name\" attribute of the fetch plan inside fetch plan config",
        description = "Reports a fetch plan, or a property inside one, without a name attribute in a fetch plan " +
            "configuration file.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> =
        FetchPlanConfigs.of(context).flatMap { document ->
            val unnamed = LinkedHashSet<XmlElement>()
            FetchPlanConfigs.fetchPlans(document).forEach { fetchPlan ->
                (sequenceOf(fetchPlan) + fetchPlan.descendants()).filterTo(unnamed) { !it.hasAttribute(NAME) }
            }
            unnamed.map {
                finding(
                    "\"name\" attribute is not specified",
                    context.locate(document.file, it),
                    "${document.file.resourcePath}#${it.name}@${it.line}",
                )
            }
        }
}
