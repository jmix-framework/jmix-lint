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

package io.jmix.lint.core.rules.entity

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.EntityAttribute
import io.jmix.lint.core.jmix.InstanceNameDeclaration
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.allAttributes
import io.jmix.lint.core.jmix.instanceNameAttributes
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.ownInstanceName
import io.jmix.lint.core.jmix.referencedEntity

/**
 * Port of Studio's `InstanceNameCyclicReferencesInspection`. Studio builds the entity's `_instance_name`
 * fetch plan, in which a reference attribute fetches the referenced entity's `_instance_name` and an
 * embedded one the embeddable's `_base`, and reports the plan when a path in it repeats a property more
 * than 32 times. That happens only when the plan reaches a cycle, which is what this rule looks for.
 */
class InstanceNameCyclicReferencesRule : Rule {

    override val info = RuleInfo(
        id = "JmixInstanceNameCyclicReferences",
        name = "Instance name cyclic references",
        description = "Reports an instance name whose attributes refer, directly or through other " +
            "entities' instance names, back to an entity on the way, so its _instance_name fetch plan is " +
            "endless.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val graph = FetchPlanGraph(context.classes)
        return context.classes.projectClasses
            .filter { it.isJmixEntity }
            .mapNotNull { entity ->
                val instanceName = entity.ownInstanceName ?: return@mapNotNull null
                val cyclic = instanceName.attributes.filter { graph.reachesCycle(it) }
                if (cyclic.isEmpty()) return@mapNotNull null
                val location = when (instanceName) {
                    is InstanceNameDeclaration.Attribute -> context.locateAnnotation(instanceName.attribute.member, Jmix.INSTANCE_NAME)
                    is InstanceNameDeclaration.Method -> context.locateAnnotation(instanceName.method, Jmix.DEPENDS_ON_PROPERTIES)
                }
                finding(
                    "Instance name attributes form cyclic _instance_name fetch plan: ${cyclic.joinToString { it.name }}",
                    location, entity.displayName,
                )
            }
    }

    /**
     * The fetch plans Studio expands for instance names. A node is the `_instance_name` or `_base` plan
     * of an entity; an edge leads from a plan to the plan a property of it fetches.
     */
    private class FetchPlanGraph(private val classes: ProjectClasses) {
        private enum class Kind { INSTANCE_NAME, BASE }

        private data class Plan(val entity: String, val kind: Kind)

        /** True if the plan is on a cycle or leads to one; null while it is being visited. */
        private val reachesCycle = HashMap<Plan, Boolean?>()

        /** True if the plan the attribute fetches is on a cycle or leads to one. */
        fun reachesCycle(attribute: EntityAttribute): Boolean = planOf(attribute)?.let(::reachesCycle) == true

        private fun reachesCycle(plan: Plan): Boolean {
            if (plan in reachesCycle) return reachesCycle[plan] ?: true
            reachesCycle[plan] = null
            val result = properties(plan).mapNotNull(::planOf).any(::reachesCycle)
            reachesCycle[plan] = result
            return result
        }

        /**
         * The properties of the plan that can fetch a plan of their own: the instance name attributes,
         * and for `_base` also the embedded attributes, which Studio adds to it.
         */
        private fun properties(plan: Plan): List<EntityAttribute> {
            val entity = classes.find(plan.entity) ?: return emptyList()
            val instanceName = classes.instanceNameAttributes(entity)
            return when (plan.kind) {
                Kind.INSTANCE_NAME -> instanceName
                Kind.BASE -> instanceName + classes.allAttributes(entity).filter { classes.referencedEntity(it)?.embedded == true }
            }
        }

        private fun planOf(attribute: EntityAttribute): Plan? {
            val referenced = classes.referencedEntity(attribute) ?: return null
            return Plan(referenced.entity.name, if (referenced.embedded) Kind.BASE else Kind.INSTANCE_NAME)
        }
    }
}
