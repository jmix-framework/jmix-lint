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
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.CLASS
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.ENTITY

class FetchPlanClassAttributeRule : Rule {

    override val info = RuleInfo(
        id = "JmixFetchPlanClassAttribute",
        name = "Required \"class\" attribute of the fetch plan",
        description = "Reports a fetch plan in a fetch plan configuration file that has neither a class nor an " +
            "entity attribute.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> =
        FetchPlanConfigs.of(context).flatMap { document ->
            FetchPlanConfigs.fetchPlans(document)
                .filter { !it.hasAttribute(CLASS) && !it.hasAttribute(ENTITY) }
                .map {
                    finding(
                        "\"class\" or \"entity\" attribute required",
                        context.locate(document.file, it),
                        "${document.file.resourcePath}#fetchPlan@${it.line}",
                    )
                }
        }
}
