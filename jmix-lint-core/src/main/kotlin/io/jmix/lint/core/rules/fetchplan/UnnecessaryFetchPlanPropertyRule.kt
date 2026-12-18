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
import io.jmix.lint.core.jmix.isTraitAttribute
import io.jmix.lint.core.jmix.ownAttributes
import io.jmix.lint.core.jmix.propertyReferenceClass
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.CLASS
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.ENTITY
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.EXTENDS
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.NAME
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.PROPERTY_FETCH_PLAN
import io.jmix.lint.core.rules.view.ViewDescriptors

/**
 * Port of Studio's `UnnecessaryFetchPlanPropertyInspection`: a property of a fetch plan that the fetch plan it
 * extends already includes, in fetch plan configuration files and in Flow UI view and fragment descriptors.
 * The extended fetch plan is a built-in one (`_base`, `_local`, `_instance_name`) or one of the module's
 * configuration files; a nested property with a `fetchPlan` attribute is checked against that fetch plan
 * of the referenced entity. Only the entity's own attributes are checked, and not those of its traits
 * (UUID, version, audit, soft delete, tenant), as in Studio. A property that widens what the extended fetch
 * plan loads isn't unnecessary: one with nested properties, or a reference with a fetch plan other than
 * the one the extended fetch plan gives it (Jmix merges the two), as on Studio's `feature/jmix-lint`
 * branch.
 */
class UnnecessaryFetchPlanPropertyRule : Rule {

    override val info = RuleInfo(
        id = "JmixUnnecessaryFetchPlanProperty",
        name = "Unnecessary fetch plan property",
        description = "Reports a property of a fetch plan that the fetch plan it extends already includes, in " +
            "fetch plan configuration files and Flow UI view and fragment descriptors.",
        defaultSeverity = Severity.INFO,
    )

    override fun check(context: LintContext): List<Finding> {
        val lookup = EntityLookup(context.classes)
        val fetchPlans = EntityFetchPlans(context, lookup)
        val documents = FetchPlanConfigs.of(context).map { it to true } + ViewDescriptors.of(context).map { it to false }
        return documents.flatMap { (document, config) ->
            FetchPlanConfigs.fetchPlans(document).flatMap { fetchPlan ->
                // An inline fetch plan takes the entity from its data container
                val className = (if (config) fetchPlan else fetchPlan.parent)?.attribute(CLASS) ?: return@flatMap emptyList()
                val entity = lookup.find(className, fetchPlan.attribute(ENTITY)) ?: return@flatMap emptyList()
                val extends = fetchPlan.attribute(EXTENDS) ?: return@flatMap emptyList()
                Check(context, fetchPlans, document).properties(entity, extends, FetchPlanConfigs.properties(fetchPlan), 0)
            }
        }
    }

    private inner class Check(val context: LintContext, val fetchPlans: EntityFetchPlans, val document: XmlDocument) {

        fun properties(entity: ClassInfo, extends: String, properties: List<XmlElement>, depth: Int): List<Finding> {
            if (depth > MAX_DEPTH) return emptyList()
            val extended = fetchPlans.byName(entity, extends).firstOrNull() ?: return emptyList()
            val attributes = entity.ownAttributes
            return properties.flatMap { property ->
                val name = property.attribute(NAME) ?: return@flatMap emptyList()
                val findings = mutableListOf<Finding>()
                val attribute = attributes.firstOrNull { it.name == name }
                val included = fetchPlans.findProperty(extended, name)
                if (attribute != null && included != null && !context.classes.isTraitAttribute(entity, attribute) &&
                    !widens(entity, property, included.first, included.second)
                ) {
                    findings += finding(
                        "Property \"$name\" is already included into \"${extended.name}\" fetch plan",
                        context.locate(document.file, property, NAME),
                        "${document.file.resourcePath}#$name@${property.line}",
                    )
                }
                val nested = FetchPlanConfigs.properties(property)
                val nestedFetchPlan = property.attribute(PROPERTY_FETCH_PLAN)
                if (nested.isNotEmpty() && nestedFetchPlan != null) {
                    context.classes.propertyReferenceClass(entity, name)?.let { referenced ->
                        findings += properties(referenced, nestedFetchPlan, nested, depth + 1)
                    }
                }
                findings
            }
        }

        /**
         * True if the property loads more than the extended fetch plan does: it has nested properties, or it
         * is a reference with a fetch plan other than the one [holder] gives it.
         */
        private fun widens(
            entity: ClassInfo,
            property: XmlElement,
            holder: EntityFetchPlans.FetchPlan,
            included: EntityFetchPlans.Property,
        ): Boolean {
            if (FetchPlanConfigs.properties(property).isNotEmpty()) return true
            val fetchPlan = property.attribute(PROPERTY_FETCH_PLAN) ?: return false
            val name = property.attribute(NAME) ?: return false
            context.classes.propertyReferenceClass(entity, name) ?: return false
            return fetchPlan != fetchPlans.givenFetchPlan(holder, included)
        }
    }

    private companion object {
        /** Nested properties are followed this deep at most. */
        const val MAX_DEPTH = 32
    }
}
