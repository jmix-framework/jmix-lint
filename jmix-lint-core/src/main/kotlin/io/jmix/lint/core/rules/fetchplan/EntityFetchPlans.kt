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
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.jmix.BuiltInFetchPlans
import io.jmix.lint.core.jmix.EntityLookup
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.allAttributes
import io.jmix.lint.core.jmix.builtInFetchPlan
import io.jmix.lint.core.jmix.entityName
import io.jmix.lint.core.jmix.idField
import io.jmix.lint.core.jmix.isJpaEntity
import io.jmix.lint.core.jmix.parentEntity
import io.jmix.lint.core.jmix.propertyReferenceClass
import io.jmix.lint.core.jmix.scopeEntities
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.CLASS
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.ENTITY
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.EXTENDS
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.NAME
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.PROPERTY_FETCH_PLAN
import java.util.concurrent.ConcurrentHashMap

/**
 * The fetch plans of entities, as Studio lists them (`EntityCacheProvider.getFetchPlans`): the built-in ones,
 * then those of the fetch plan configuration files that name the entity, by class or by entity name, in file
 * order: of the add-ons and the modules the module depends on first, as Jmix deploys them, then the module's.
 *
 * A fetch plan that one of them extends, or that a reference is loaded with, but that isn't found, such as one of
 * an add-on whose files aren't on the classpath, isn't known: a path through it counts as loaded, so that nothing
 * is reported for it.
 */
internal class EntityFetchPlans(private val context: LintContext, private val lookup: EntityLookup) {

    /** A fetch plan with its own properties, by name, and the fetch plan it extends. */
    class FetchPlan(
        val entity: ClassInfo,
        val name: String,
        val properties: Map<String, Property>,
        val parentName: String?,
        /** One of the fetch plans Jmix defines for every entity, not redefined in a configuration file. */
        val builtIn: Boolean = false,
        /** Defined in a configuration file of an add-on or of another module of the build. */
        val library: Boolean = false,
    )

    /**
     * A property of a fetch plan: the fetch plan it names for a reference, if any, whether it has nested
     * properties, and those of them that have a name.
     */
    class Property(val name: String, val fetchPlan: String?, val nested: Boolean, val children: Map<String, Property> = emptyMap())

    private val shared: Map<String, List<FetchPlan>> by lazy {
        (FetchPlanConfigs.ofLibraries(context).map { it to true } + FetchPlanConfigs.of(context).map { it.root to false })
            .flatMap { (root, library) -> root.children.filter { it.name == FetchPlanConfigs.FETCH_PLAN }.map { it to library } }
            .mapNotNull { (element, library) ->
                val name = element.attribute(NAME)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val entity = lookup.find(element.attribute(CLASS), element.attribute(ENTITY))
                    ?: element.attribute(ENTITY)?.takeIf { element.attribute(CLASS) == null }?.let { classpathEntities[it] }
                    ?: return@mapNotNull null
                FetchPlan(entity, name, properties(element), element.attribute(EXTENDS), library = library)
            }
            .groupBy { it.entity.name }
    }

    /**
     * The entities of the compile classpath by entity name, which the fetch plans of add-ons name theirs by, as Jmix
     * resolves an entity name among all entities. The module's own come first through [lookup].
     */
    private val classpathEntities: Map<String, ClassInfo> by lazy {
        context.scopeEntities().filter { !it.isOwn }.groupBy { it.info.entityName }.mapValues { it.value.first().info }
    }

    /** An inline fetch plan, such as that of a data container, of [entity]. */
    fun inline(entity: ClassInfo, element: XmlElement): FetchPlan =
        FetchPlan(entity, INLINE, properties(element), element.attribute(EXTENDS))

    /**
     * True if the fetch plan loads the property path, such as `customer.address` (Studio's
     * `FetchPlanController.getFetchPlanPropertiesPaths`): each property is in the fetch plan or one it
     * extends, and the next one in the nested properties of a reference or in the fetch plan it is loaded
     * with. The entity's id is always loaded, and so are the attributes that Jmix and EclipseLink add to every
     * fetch group ([alwaysLoaded]). A path through a fetch plan that isn't found counts as loaded.
     */
    fun includesPath(fetchPlan: FetchPlan, path: List<String>): Boolean = includesPath(fetchPlan, path, 0)

    private fun includesPath(fetchPlan: FetchPlan, path: List<String>, depth: Int): Boolean {
        val name = path.firstOrNull() ?: return true
        val found = findProperty(fetchPlan, name)
        if (found == null && hasUnknownParent(fetchPlan)) return true
        if (path.size == 1) {
            return found != null || (depth == 0 && context.classes.idField(fetchPlan.entity)?.name == name) ||
                name in alwaysLoaded(fetchPlan.entity)
        }
        if (found == null || depth >= MAX_PATH_DEPTH) return false
        val (holder, property) = found
        val referenced = context.classes.propertyReferenceClass(fetchPlan.entity, name) ?: return false
        val nested = if (property.children.isNotEmpty()) {
            FetchPlan(referenced, INLINE, property.children, property.fetchPlan)
        } else {
            val nestedName = givenFetchPlan(holder, property) ?: return false
            byName(referenced, nestedName).lastOrNull() ?: return true
        }
        return includesPath(nested, path.drop(1), depth + 1)
    }

    /** True if the fetch plan, or one it extends, extends a fetch plan that isn't found. */
    private fun hasUnknownParent(fetchPlan: FetchPlan): Boolean =
        generateSequence(fetchPlan) { parent(it) }.take(MAX_DEPTH).any { !it.parentName.isNullOrBlank() && parent(it) == null }

    /**
     * The attributes of a JPA entity that are loaded whatever the fetch plan: the `@Version` attribute, which
     * EclipseLink's minimal fetch group has with the id; the soft-delete attributes (`@DeletedDate`, `@DeletedBy`)
     * of an entity that has `@DeletedDate`, and the `@JmixGeneratedValue` UUID of an entity whose id isn't a UUID,
     * which Jmix's `FetchGroupManager.processFetchPlan` adds to every fetch group.
     */
    private fun alwaysLoaded(entity: ClassInfo): Set<String> = alwaysLoaded.getOrPut(entity.name) {
        if (!entity.isJpaEntity) return@getOrPut emptySet()
        val attributes = context.classes.allAttributes(entity)
        val softDelete = attributes.any { it.member.hasAnnotation(Jmix.DELETED_DATE) }
        val uuidId = context.classes.idField(entity)?.typeName == UUID
        attributes.filter { attribute ->
            attribute.member.hasAnnotation(*Jpa.VERSION) ||
                (softDelete && attribute.member.hasAnnotation(Jmix.DELETED_DATE, Jmix.DELETED_BY)) ||
                (!uuidId && !attribute.isId && attribute.typeName == UUID && attribute.member.hasAnnotation(Jmix.JMIX_GENERATED_VALUE))
        }.map { it.name }.toSet()
    }

    private val alwaysLoaded = ConcurrentHashMap<String, Set<String>>()

    /** The entity's fetch plans with this name. */
    fun byName(entity: ClassInfo, name: String): List<FetchPlan> {
        val builtIn = context.classes.builtInFetchPlan(entity, name)
            ?.let { names -> FetchPlan(entity, name, names.associateWith { Property(it, null, false) }, null, builtIn = true) }
        return listOfNotNull(builtIn) + shared[entity.name].orEmpty().filter { it.name == name }
    }

    /**
     * The property as the fetch plan includes it, itself or through one of the fetch plans it extends
     * (Studio's `getPropertyEx`), with the fetch plan that holds it; null if it doesn't include it.
     */
    fun findProperty(fetchPlan: FetchPlan, name: String): Pair<FetchPlan, Property>? =
        generateSequence(fetchPlan) { parent(it) }.take(MAX_DEPTH).firstNotNullOfOrNull { holder ->
            holder.properties[name]?.let { holder to it }
        }

    /**
     * The fetch plan with which [holder] loads a reference or embedded [property], as Jmix merges it into a
     * fetch plan that extends [holder]: `_base` from `_base` and `_instance_name` from `_instance_name`, as
     * `FetchPlanRepositoryImpl` builds them; the one the property names in a configuration file; null for
     * nested properties, an inline fetch plan that no name matches, or none.
     */
    fun givenFetchPlan(holder: FetchPlan, property: Property): String? = when {
        holder.builtIn -> holder.name.takeIf { it == BuiltInFetchPlans.BASE || it == BuiltInFetchPlans.INSTANCE_NAME }
        property.nested -> null
        else -> property.fetchPlan
    }

    /**
     * The fetch plan that this one extends (Studio's `FetchPlan.getParent`): the last of the entity's fetch
     * plans with that name, else of its parent entities. A fetch plan that extends its own name extends the
     * one before it, such as the built-in fetch plan it redefines.
     */
    private fun parent(fetchPlan: FetchPlan): FetchPlan? {
        val parentName = fetchPlan.parentName?.takeIf { it.isNotBlank() } ?: return null
        if (parentName == fetchPlan.name) {
            val sameName = byName(fetchPlan.entity, parentName)
            return sameName.takeWhile { it !== fetchPlan }.lastOrNull()
        }
        return generateSequence(fetchPlan.entity) { context.classes.parentEntity(it) }
            .take(MAX_DEPTH)
            .firstNotNullOfOrNull { byName(it, parentName).lastOrNull() }
    }

    private fun properties(element: XmlElement): Map<String, Property> =
        FetchPlanConfigs.properties(element)
            .mapNotNull { property ->
                val propertyName = property.attribute(NAME) ?: return@mapNotNull null
                val nested = FetchPlanConfigs.properties(property)
                Property(propertyName, property.attribute(PROPERTY_FETCH_PLAN), nested.isNotEmpty(), properties(property))
            }
            .associateBy { it.name }

    private companion object {
        const val UUID = "java.util.UUID"

        const val MAX_DEPTH = 32

        /** Studio follows paths six properties deep at most. */
        const val MAX_PATH_DEPTH = 5

        /** The name of an inline fetch plan; Jmix gives it none. */
        const val INLINE = ""
    }
}
