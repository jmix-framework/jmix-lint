package io.jmix.lint.core.rules.fetchplan

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.jmix.BuiltInFetchPlans
import io.jmix.lint.core.jmix.EntityLookup
import io.jmix.lint.core.jmix.builtInFetchPlan
import io.jmix.lint.core.jmix.parentEntity
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.CLASS
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.ENTITY
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.EXTENDS
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.NAME
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs.PROPERTY_FETCH_PLAN

/**
 * The fetch plans of entities, as Studio lists them (`EntityCacheProvider.getFetchPlans`): the built-in ones,
 * then those of the module's fetch plan configuration files that name the entity, by class or by entity
 * name, in file order.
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
    )

    /** A property of a fetch plan: the fetch plan it names for a reference, if any, and whether it has nested properties. */
    class Property(val name: String, val fetchPlan: String?, val nested: Boolean)

    private val shared: Map<String, List<FetchPlan>> by lazy {
        FetchPlanConfigs.of(context)
            .flatMap { document -> document.root.children.filter { it.name == FetchPlanConfigs.FETCH_PLAN } }
            .mapNotNull { element ->
                val name = element.attribute(NAME)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val entity = lookup.find(element.attribute(CLASS), element.attribute(ENTITY)) ?: return@mapNotNull null
                val properties = FetchPlanConfigs.properties(element)
                    .mapNotNull { property ->
                        val propertyName = property.attribute(NAME) ?: return@mapNotNull null
                        Property(propertyName, property.attribute(PROPERTY_FETCH_PLAN), FetchPlanConfigs.properties(property).isNotEmpty())
                    }
                    .associateBy { it.name }
                FetchPlan(entity, name, properties, element.attribute(EXTENDS))
            }
            .groupBy { it.entity.name }
    }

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

    private companion object {
        const val MAX_DEPTH = 32
    }
}
