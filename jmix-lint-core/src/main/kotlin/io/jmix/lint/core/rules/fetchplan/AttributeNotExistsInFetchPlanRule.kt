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
import io.jmix.lint.core.jmix.EntityAttribute
import io.jmix.lint.core.jmix.EntityLookup
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.allAttributes
import io.jmix.lint.core.jmix.isEmbeddable
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.isPersistent
import io.jmix.lint.core.jmix.isTraitAttribute
import io.jmix.lint.core.jmix.propertyReferenceClass
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.view.DescriptorInheritance
import io.jmix.lint.core.rules.view.DescriptorScope
import io.jmix.lint.core.rules.view.ViewDescriptors

/**
 * Port of Studio's `AttributeNotExistsInFetchPlanInspection` for Flow UI descriptors: a property path bound to a
 * data container that the container's fetch plan doesn't load.
 *
 * The descriptor is first merged into those it extends, as Jmix merges them ([DescriptorScope]); only an attribute
 * the descriptor itself gives is reported, so that a column added to a grid of the parent is checked against the
 * container of the parent, with its fetch plan merged with the one the descriptor adds to it. When one of the
 * descriptors it extends isn't found, nothing is reported: the fetch plan of a container may have properties
 * there.
 *
 * An element with `dataContainer` names a container of the `data` element that has a `class` and a fetch plan,
 * inline or named by its `fetchPlan` attribute; a container without either isn't checked. If the element has `columns`, the `property` and `id` attributes in them are checked, else the `property`
 * attributes of the element and of everything inside it; an element inside that names a data container of its own
 * is left, with everything inside it, to the check of its own container.
 *
 * A path is checked if every property of it is an attribute of the entity, or of the entity the property before
 * refers to; an attribute of an embeddable isn't. A property that isn't persistent, such as a getter annotated
 * `@JmixProperty`, ends the path: Jmix loads nothing under it by the fetch plan (`FetchGroupManager` follows JPA
 * properties only), so what the getter reads can't be told. The path is reported when the fetch plan doesn't load it
 * (`includesPath`) and its last attribute is persistent, or isn't and loads none of the properties its
 * `@DependsOnProperties` names, which are paths from the entity that declares it; and for an attribute of a trait
 * (audit, soft delete, version...) of a referenced entity, when the fetch plan doesn't load that reference. What
 * Jmix loads whatever the fetch plan, such as the version, counts as loaded, and so does a path through a fetch plan
 * that isn't found, such as one of an add-on whose files aren't on the classpath ([EntityFetchPlans]).
 */
class AttributeNotExistsInFetchPlanRule : Rule {

    override val info = RuleInfo(
        id = "JmixAttributeNotExistsInFetchPlan",
        name = "Attribute is not included into the fetch plan",
        description = "Reports a property of a component or grid column bound to a data container that the " +
            "container's fetch plan doesn't load.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val fetchPlans = EntityFetchPlans(context, EntityLookup(context.classes))
        val inheritance = DescriptorInheritance(context)
        return ViewDescriptors.of(context).flatMap { document ->
            val scope = inheritance.scope(document)
            if (scope.complete) Check(context, fetchPlans, document, scope).run() else emptyList()
        }
    }

    private inner class Check(
        val context: LintContext,
        val fetchPlans: EntityFetchPlans,
        val document: XmlDocument,
        val scope: DescriptorScope,
    ) {
        private val findings = mutableListOf<Finding>()

        private val dataElements: List<XmlElement> = scope.dataElements()

        fun run(): List<Finding> {
            for (element in scope.all()) {
                val containerId = element.attribute(DATA_CONTAINER)?.takeIf { it.isNotBlank() } ?: continue
                val container = findContainer(containerId) ?: continue
                val fetchPlan = fetchPlan(container) ?: continue
                val owner = PlanOwner(containerId, inline = container.children.any { it.name == FETCH_PLAN })
                val columns = element.children.firstOrNull { it.name == COLUMNS }
                if (columns != null) {
                    columns.children.filterNot(::hasOwnContainer).forEach { column -> visit(column, fetchPlan, owner, checkId = true) }
                } else {
                    visit(element, fetchPlan, owner, checkId = false)
                }
            }
            return findings
        }

        /** The data component with the id, nested ones included. */
        private fun findContainer(id: String): XmlElement? =
            dataElements.asSequence().flatMap { it.descendants() }.firstOrNull { it.attribute(ID) == id }

        /** The container's inline fetch plan, else the one its `fetchPlan` attribute names; null without either. */
        private fun fetchPlan(container: XmlElement): EntityFetchPlans.FetchPlan? {
            val className = container.attribute(CLASS)?.takeIf { it.isNotEmpty() } ?: return null
            val entity = context.classes.find(className)?.takeIf { it.isJmixEntity } ?: return null
            container.children.firstOrNull { it.name == FETCH_PLAN }?.let { return fetchPlans.inline(entity, it) }
            val name = container.attribute(FETCH_PLAN) ?: return null
            return fetchPlans.byName(entity, name).lastOrNull()
        }

        /** The data container whose fetch plan is checked, and whether the plan is its inline `fetchPlan`. */
        private inner class PlanOwner(val containerId: String, val inline: Boolean)

        /** The paths of [root] and of everything inside it, but for what names a data container of its own. */
        private fun visit(root: XmlElement, fetchPlan: EntityFetchPlans.FetchPlan, owner: PlanOwner, checkId: Boolean) {
            if (checkId) checkPath(root, ID, fetchPlan, owner)
            checkPath(root, PROPERTY, fetchPlan, owner)
            root.children.filterNot(::hasOwnContainer).forEach { visit(it, fetchPlan, owner, checkId) }
        }

        private fun hasOwnContainer(element: XmlElement): Boolean = element.attribute(DATA_CONTAINER)?.isNotBlank() == true

        private fun checkPath(element: XmlElement, attribute: String, fetchPlan: EntityFetchPlans.FetchPlan, planOwner: PlanOwner) {
            val value = element.attribute(attribute)?.takeIf { it.isNotBlank() } ?: return
            val own = scope.own(element, attribute) ?: return
            val fullPath = value.split('.').dropLastWhile { it.isEmpty() }
            val attributes = resolve(fetchPlan.entity, fullPath) ?: return
            // A property that isn't persistent ends the path
            val end = attributes.dropLast(1).indexOfFirst { !it.isPersistent }.let { if (it < 0) attributes.size else it + 1 }
            val path = fullPath.take(end)
            val entityAttribute = attributes[end - 1]
            val owner = entityAttribute.member.declaringClass
            val reported = if (context.classes.isTraitAttribute(owner, entityAttribute) && path.size > 1 &&
                !fetchPlans.includesPath(fetchPlan, path.dropLast(1))
            ) {
                true
            } else if (!fetchPlans.includesPath(fetchPlan, path) && !owner.isEmbeddable) {
                val dependsOn = entityAttribute.member.annotation(Jmix.DEPENDS_ON_PROPERTIES)?.strings(VALUE).orEmpty()
                val ownerPath = path.dropLast(1)
                entityAttribute.isPersistent ||
                    dependsOn.isNotEmpty() && dependsOn.none { fetchPlans.includesPath(fetchPlan, ownerPath + it.split('.')) }
            } else {
                false
            }
            if (reported) {
                findings += finding(
                    "This attribute is not included into the fetch plan",
                    context.locate(document.file, own, attribute),
                    "${document.file.resourcePath}#${own.attribute(ID) ?: own.name}@${own.line}",
                    severity = severity(path, fetchPlan),
                    hint = fetchPlanHint(path, fetchPlan, planOwner),
                )
            }
        }

        /**
         * [Severity.ERROR] when the first attribute of [path] that the fetch plan doesn't load is a local one: Jmix
         * throws "Cannot get unfetched attribute" when it is read (`JmixEntityFetchGroup`). [Severity.WARNING] when it
         * is a reference, which Jmix loads lazily, with a query for each instance. An attribute that isn't persistent
         * is read through the attributes its `@DependsOnProperties` names, so it is as severe as the worst of them.
         */
        private fun severity(path: List<String>, fetchPlan: EntityFetchPlans.FetchPlan, depth: Int = 0): Severity {
            val attributes = resolve(fetchPlan.entity, path) ?: return Severity.WARNING
            val missing = path.indices.firstOrNull { !fetchPlans.includesPath(fetchPlan, path.take(it + 1)) } ?: return Severity.WARNING
            val attribute = attributes[missing]
            if (!attribute.isPersistent) {
                val dependsOn = attribute.member.annotation(Jmix.DEPENDS_ON_PROPERTIES)?.strings(VALUE).orEmpty()
                if (depth >= MAX_DEPENDS_ON_DEPTH) return Severity.WARNING
                val worst = dependsOn.map { severity(path.take(missing) + it.split('.'), fetchPlan, depth + 1) }
                return if (Severity.ERROR in worst) Severity.ERROR else Severity.WARNING
            }
            var owner = fetchPlan.entity
            for (name in path.take(missing)) owner = context.classes.propertyReferenceClass(owner, name) ?: owner
            val referenced = context.classes.propertyReferenceClass(owner, path[missing])
            return if (referenced != null && !referenced.isEmbeddable) Severity.WARNING else Severity.ERROR
        }

        private fun fetchPlanHint(path: List<String>, fetchPlan: EntityFetchPlans.FetchPlan, owner: PlanOwner): String =
            FetchPlanHints.addTo(path, fetchPlan, owner.containerId, owner.inline)

        /**
         * The attributes of the path: each property an attribute of the entity, or of the entity the one before refers
         * to (Studio stays with the entity after a property that refers to none); null if one isn't found.
         */
        private fun resolve(root: ClassInfo, path: List<String>): List<EntityAttribute>? {
            var entity = root
            return path.map { name ->
                val attribute = context.classes.allAttributes(entity).lastOrNull { it.name == name } ?: return null
                context.classes.propertyReferenceClass(entity, name)?.let { entity = it }
                attribute
            }.takeIf { it.isNotEmpty() }
        }
    }

    private companion object {
        /** How many `@DependsOnProperties` are followed from an attribute that isn't persistent. */
        const val MAX_DEPENDS_ON_DEPTH = 3

        const val DATA_CONTAINER = "dataContainer"
        const val COLUMNS = "columns"
        const val ID = "id"
        const val PROPERTY = "property"
        const val CLASS = "class"
        const val FETCH_PLAN = "fetchPlan"
        const val VALUE = "value"
    }
}
