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
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.dataStoreName
import io.jmix.lint.core.jmix.isJpaEntity
import io.jmix.lint.core.jmix.scopeEntities

/**
 * Port of Studio's `UniqueEntityNameInspection`: an entity name, the `name` of `@JmixEntity` or `@Entity`, that
 * another entity of the module or of its compile classpath (the modules it depends on, add-ons and libraries) also
 * declares, as Studio searches the module's resolve scope. A class that declares the same name in both annotations
 * counts once.
 *
 * An `ERROR` where the application fails to start: two JPA entities of one data store with one `@Entity` name, which
 * EclipseLink refuses ("Entity name must be unique in a persistence unit"), and any two entities with one name since
 * Jmix 3.1, whose `MetaModelLoader.createClass` throws "Duplicate entity name". Before, Jmix registers the second class
 * under the name in place of the first, a `WARNING`; so is a project whose Jmix isn't found.
 */
class UniqueEntityNameRule : Rule {

    override val info = RuleInfo(
        id = "JmixUniqueEntityName",
        name = "Entity name not unique",
        description = "Reports an entity name (@JmixEntity or @Entity name) that another entity of the module, " +
            "the modules it depends on or its libraries also declares.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val entities = context.scopeEntities()
        val duplicated = entities.flatMap { declaredNames(it.info) }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        if (duplicated.isEmpty()) return emptyList()
        val checksNames = jmixChecksNames(context)
        return entities.filter { it.isOwn }.flatMap { entity ->
            ANNOTATIONS.mapNotNull { typeName ->
                val name = entity.info.annotation(typeName)?.string(NAME)?.takeIf { it in duplicated } ?: return@mapNotNull null
                val others = entities.filter { it.info.name != entity.info.name && name in declaredNames(it.info) }
                val fails = checksNames || others.any { sameJpaEntityName(entity.info, it.info, name) }
                finding(
                    "Entity name already exists",
                    context.locateAnnotation(entity.info, typeName, 0, NAME),
                    "${entity.info.displayName}@${typeName.substringAfterLast('.')}:$name",
                    severity = if (fails) Severity.ERROR else Severity.WARNING,
                    hint = "${others.first().described} has the name `$name` too.",
                )
            }
        }
    }

    /** True if the project's Jmix fails on two entities with one name: its `MetaModelLoader` has the message, since 3.1. */
    private fun jmixChecksNames(context: LintContext): Boolean =
        context.classes.find(META_MODEL_LOADER)?.stringConstants?.any { it.startsWith(DUPLICATE_NAME_MESSAGE) } == true

    /** True if both are JPA entities of one data store, so of one persistence unit, with [name] in `@Entity`. */
    private fun sameJpaEntityName(entity: ClassInfo, other: ClassInfo, name: String): Boolean =
        listOf(entity, other).all { it.isJpaEntity && it.annotation(*Jpa.ENTITY)?.string(NAME) == name } &&
            entity.dataStoreName == other.dataStoreName

    private fun declaredNames(entity: ClassInfo): Set<String> =
        ANNOTATIONS.mapNotNull { entity.annotation(it)?.string(NAME)?.takeIf(String::isNotEmpty) }.toSet()

    private companion object {
        const val NAME = "name"
        const val META_MODEL_LOADER = "io.jmix.core.impl.MetaModelLoader"
        const val DUPLICATE_NAME_MESSAGE = "Duplicate entity name"
        val ANNOTATIONS = listOf(Jmix.JMIX_ENTITY) + Jpa.ENTITY
    }
}
