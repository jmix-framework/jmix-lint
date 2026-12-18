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
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.dataStoreName
import io.jmix.lint.core.jmix.scopeEntities
import io.jmix.lint.core.jmix.tableName

/**
 * Port of Studio's `UniqueTableNameInspection`: an entity's `@Table` name that another entity of the same data
 * store has as its table, among the entities of the module and of its compile classpath (the modules it depends
 * on, add-ons and libraries), as Studio searches the module's resolve scope. Data stores are compared by name
 * (`@Store`, else `main` for a JPA entity). Names are compared ignoring case, as databases treat names that aren't
 * quoted; a quoted name only with the same spelling. An entity isn't compared with its own parents and children:
 * an entity that replaces another shares its table by design.
 */
class UniqueTableNameRule : Rule {

    override val info = RuleInfo(
        id = "JmixUniqueTableName",
        name = "Entity table name not unique",
        description = "Reports a @Table name that another entity of the same data store, in the module, the " +
            "modules it depends on or its libraries, has as its table.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        val entities = context.scopeEntities()
        val tables = entities.mapNotNull { entity -> classes.tableName(entity.info)?.let { entity.info to it } }
        return entities.filter { it.isOwn }.mapNotNull { entity ->
            val annotation = entity.info.annotation(*Jpa.TABLE) ?: return@mapNotNull null
            val table = annotation.string(NAME)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val dataStore = entity.info.dataStoreName
            val (other, otherTable) = tables.firstOrNull { (other, otherTable) ->
                other.name != entity.info.name && other.dataStoreName == dataStore && sameTable(table, otherTable) &&
                    !classes.extends(other, entity.info.name) && !classes.extends(entity.info, other.name)
            } ?: return@mapNotNull null
            val described = entities.first { it.info === other }.described
            finding(
                "Entity with the same table name already exists",
                context.locateAnnotation(entity.info, annotation.typeName, 0, NAME),
                "${entity.info.displayName}@Table",
                hint = "$described is mapped to the table `$otherTable` too.",
            )
        }
    }

    /** The same table: names that aren't quoted ignoring case, a quoted name with the same spelling. */
    private fun sameTable(name: String, other: String): Boolean =
        if (isQuoted(name) || isQuoted(other)) name == other else name.equals(other, ignoreCase = true)

    private fun isQuoted(name: String): Boolean = name.any { it in QUOTES }

    private companion object {
        const val NAME = "name"
        const val QUOTES = "\"'`"
    }
}
