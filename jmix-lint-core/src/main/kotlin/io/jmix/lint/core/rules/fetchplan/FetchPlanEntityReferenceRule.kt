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
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.EntityLookup
import io.jmix.lint.core.jmix.propertyReferenceClass
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.CLASS
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.ENTITY
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.NAME
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.PROPERTY_FETCH_PLAN
import io.jmix.lint.core.rules.view.ViewDescriptors

/**
 * Port of Studio's `FetchPlanEntityReferenceInspection`: a property with a `fetchPlan` attribute or nested
 * properties whose attribute isn't a reference to an entity, in fetch plan configuration files and in the
 * inline fetch plans of Flow UI view and fragment descriptors, whose data container names the entity.
 * Studio checks Flow UI descriptors as changed on its `feature/jmix-lint` branch, and Classic UI screen
 * descriptors, which jmix-lint doesn't support.
 */
class FetchPlanEntityReferenceRule : Rule {

    override val info = RuleInfo(
        id = "JmixFetchPlanEntityReference",
        name = "Fetch plan property does not point to entity",
        description = "Reports a property of a fetch plan that has a fetchPlan attribute or nested properties " +
            "although its attribute isn't a reference to an entity, in fetch plan configuration files and Flow " +
            "UI view and fragment descriptors.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val lookup = EntityLookup(context.classes)
        val documents = FetchPlanConfigs.of(context).map { it to true } + ViewDescriptors.of(context).map { it to false }
        return documents.flatMap { (document, config) ->
            FetchPlanConfigs.fetchPlans(document).flatMap { fetchPlan ->
                // An inline fetch plan takes the entity from its data container
                val className = (if (config) fetchPlan else fetchPlan.parent)?.attribute(CLASS)
                val entity = lookup.find(className, fetchPlan.attribute(ENTITY)) ?: return@flatMap emptyList()
                check(context, document, entity, FetchPlanConfigs.properties(fetchPlan), 0)
            }
        }
    }

    private fun check(context: LintContext, document: XmlDocument, entity: ClassInfo, properties: List<XmlElement>, depth: Int): List<Finding> {
        if (depth > MAX_DEPTH) return emptyList()
        return properties.flatMap { property ->
            val name = property.attribute(NAME) ?: return@flatMap emptyList()
            val reference by lazy { context.classes.propertyReferenceClass(entity, name) }
            val findings = mutableListOf<Finding>()
            if (property.hasAttribute(PROPERTY_FETCH_PLAN) && reference == null) {
                findings += finding(context, document, property, name, PROPERTY_FETCH_PLAN)
            }
            val nested = FetchPlanConfigs.properties(property)
            if (nested.isNotEmpty()) {
                val referenced = reference
                if (referenced == null) {
                    findings += finding(context, document, property, name, null)
                } else {
                    findings += check(context, document, referenced, nested, depth + 1)
                }
            }
            findings
        }
    }

    private fun finding(context: LintContext, document: XmlDocument, property: XmlElement, name: String, attribute: String?) =
        finding(
            "Property \"$name\" does not point to entity",
            context.locate(document.file, property, attribute),
            "${document.file.resourcePath}#$name@${property.line}${attribute?.let { ":$it" }.orEmpty()}",
        )

    private companion object {
        /** Nested properties are followed this deep at most. */
        const val MAX_DEPTH = 32
    }
}
