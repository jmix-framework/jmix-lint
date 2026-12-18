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
import io.jmix.lint.core.jmix.entityName
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.CLASS
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.ENTITY
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.FETCH_PLAN
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.NAME

class DuplicateFetchPlanNameRule : Rule {

    override val info = RuleInfo(
        id = "JmixDuplicateFetchPlanName",
        name = "Fetch plan name already exist for entity",
        description = "Reports fetch plans of the same entity with the same name in one fetch plan configuration " +
            "file. The entity may be given by class or by entity name.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val entityClassesByName: Map<String, String> by lazy {
            context.classes.projectClasses.filter { it.isJmixEntity }.associate { it.entityName to it.name }
        }
        return FetchPlanConfigs.of(context).flatMap { document ->
            document.root.children
                .filter { it.name == FETCH_PLAN && !it.attribute(NAME).isNullOrBlank() }
                .mapNotNull { fetchPlan -> entityKey(fetchPlan, entityClassesByName)?.let { (fetchPlan.attribute(NAME) to it) to fetchPlan } }
                .groupBy({ it.first }, { it.second })
                .filterValues { it.size > 1 }
                .flatMap { (key, fetchPlans) ->
                    // Jmix deploys the first of them and ignores the others (FetchPlanRepositoryImpl)
                    val first = fetchPlans.first()
                    fetchPlans.map {
                        finding(
                            "Fetch plan with same name already exist for entity",
                            context.locate(document.file, it, NAME),
                            "${document.file.resourcePath}#${key.first}@${it.line}",
                            hint = if (it === first) {
                                "Jmix uses this one and ignores the fetch plan at line ${fetchPlans.drop(1).joinToString(", ") { other -> other.line.toString() }}."
                            } else {
                                "Jmix ignores this one and uses the fetch plan at line ${first.line}: merge them, or rename this one."
                            },
                        )
                    }
                }
        }
    }

    /** The entity class name; the entity name itself if no entity of the module has it. */
    private fun entityKey(fetchPlan: XmlElement, entityClassesByName: Map<String, String>): String? {
        fetchPlan.attribute(CLASS)?.takeIf { it.isNotBlank() }?.let { return it }
        val entity = fetchPlan.attribute(ENTITY)?.takeIf { it.isNotBlank() } ?: return null
        return entityClassesByName[entity] ?: "entity:$entity"
    }
}
