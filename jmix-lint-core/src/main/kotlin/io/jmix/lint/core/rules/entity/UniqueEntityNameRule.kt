package io.jmix.lint.core.rules.entity

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.scopeEntities

/**
 * Port of Studio's `UniqueEntityNameInspection`: an entity name, the `name` of `@JmixEntity` or `@Entity`, that
 * another entity of the module or of its compile classpath (the modules it depends on, add-ons and libraries) also
 * declares, as Studio searches the module's resolve scope. A class that declares the same name in both annotations
 * counts once.
 */
class UniqueEntityNameRule : Rule {

    override val info = RuleInfo(
        id = "JmixUniqueEntityName",
        name = "Entity name not unique",
        description = "Reports an entity name (@JmixEntity or @Entity name) that another entity of the module, " +
            "the modules it depends on or its libraries also declares.",
    )

    override fun check(context: LintContext): List<Finding> {
        val entities = context.scopeEntities()
        val duplicated = entities.flatMap { declaredNames(it.info) }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        if (duplicated.isEmpty()) return emptyList()
        return entities.filter { it.isOwn }.flatMap { entity ->
            ANNOTATIONS.mapNotNull { typeName ->
                val name = entity.info.annotation(typeName)?.string(NAME)?.takeIf { it in duplicated } ?: return@mapNotNull null
                finding(
                    "Entity name already exists",
                    context.locateAnnotation(entity.info, typeName, 0, NAME),
                    "${entity.info.displayName}@${typeName.substringAfterLast('.')}:$name",
                )
            }
        }
    }

    private fun declaredNames(entity: ClassInfo): Set<String> =
        ANNOTATIONS.mapNotNull { entity.annotation(it)?.string(NAME)?.takeIf(String::isNotEmpty) }.toSet()

    private companion object {
        const val NAME = "name"
        val ANNOTATIONS = listOf(Jmix.JMIX_ENTITY) + Jpa.ENTITY
    }
}
