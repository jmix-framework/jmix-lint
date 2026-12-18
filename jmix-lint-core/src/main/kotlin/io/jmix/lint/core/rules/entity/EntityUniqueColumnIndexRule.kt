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
import io.jmix.lint.core.bytecode.AnnotationInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.isJmixEntity

class EntityUniqueColumnIndexRule : Rule {

    override val info = RuleInfo(
        id = "JmixEntityUniqueColumnIndex",
        name = "Index column marked both unique and non-unique",
        description = "Reports a column that a single-column @Index of @Table declares non-unique while the " +
            "@JoinColumn of a field declares it unique. Both places are reported.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity }
            .flatMap { entity ->
                val table = entity.annotation(*Jpa.TABLE) ?: return@flatMap emptyList()
                // As in Studio: one entry per column, the last index or field wins
                val indexes = table.annotations("indexes")
                    .mapNotNull { index -> columns(index)?.singleOrNull()?.let { it to index } }
                    .toMap()
                val joinColumns = entity.fields
                    .mapNotNull { field ->
                        val joinColumn = field.annotation(*Jpa.JOIN_COLUMN) ?: return@mapNotNull null
                        val name = joinColumn.string("name") ?: return@mapNotNull null
                        name to (field to (joinColumn.boolean("unique") ?: false))
                    }
                    .toMap()
                indexes.flatMap { (column, index) ->
                    val (field, fieldUnique) = joinColumns[column] ?: return@flatMap emptyList()
                    if (!fieldUnique || index.boolean("unique") == true) return@flatMap emptyList()
                    listOf(
                        finding(MESSAGE, context.locateString(entity, index.string("columnList")!!), "${entity.displayName}@index:$column"),
                        finding(MESSAGE, context.locate(field), field.displayName),
                    )
                }
            }

    /** Columns of the index, as Studio splits `columnList`. */
    private fun columns(index: AnnotationInfo): List<String>? =
        index.string("columnList")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }

    private companion object {
        const val MESSAGE = "Same index column marked as unique and not unique."
    }
}
