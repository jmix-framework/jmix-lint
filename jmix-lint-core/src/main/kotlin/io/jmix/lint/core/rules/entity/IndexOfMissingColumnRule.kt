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
import io.jmix.lint.core.Hints
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.columnNames
import io.jmix.lint.core.jmix.discriminatorColumn
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.trimQuotes

class IndexOfMissingColumnRule : Rule {

    override val info = RuleInfo(
        id = "JmixIndexOfMissingColumn",
        name = "Index points to a non-existent column",
        description = "Reports an @Index (columnList) or @UniqueConstraint (columnNames) in @Table that names a " +
            "column the entity doesn't have. Columns are named as in Studio's entity model: @Column or " +
            "@JoinColumn names, defaults for attributes without them, inherited and embedded attributes " +
            "included, and the discriminator column. Compared ignoring case and quotes.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity }
            .flatMap { entity ->
                val table = entity.annotation(*Jpa.TABLE) ?: return@flatMap emptyList()
                val columnNames by lazy {
                    context.classes.columnNames(entity) + listOfNotNull(context.classes.discriminatorColumn(entity))
                }
                val columns by lazy { columnNames.map { it.lowercase() }.toSet() }
                fun hint(column: String) = Hints.alternatives(trimQuotes(column), columnNames.map(::trimQuotes), "columns of the table")
                fun isMissing(column: String) = column.isNotEmpty() && trimQuotes(column).lowercase() !in columns
                val indexFindings = table.annotations("indexes").mapNotNull { index ->
                    val columnList = index.string("columnList") ?: return@mapNotNull null
                    val missing = columnList.split(',').map(::withoutOrder).firstOrNull(::isMissing)
                        ?: return@mapNotNull null
                    finding(
                        message(missing),
                        context.locateString(entity, columnList),
                        "${entity.displayName}@index:$columnList",
                        hint = hint(missing),
                    )
                }
                val constraintFindings = table.annotations("uniqueConstraints").mapNotNull { constraint ->
                    val missing = constraint.strings("columnNames").map { it.trim() }.firstOrNull(::isMissing)
                        ?: return@mapNotNull null
                    finding(message(missing), context.locateString(entity, missing), "${entity.displayName}@unique:$missing", hint = hint(missing))
                }
                indexFindings + constraintFindings
            }

    private fun message(column: String) = "Index points to a non-existent column: $column"

    /** `CODE DESC` → `CODE`: JPA's `columnList` may give an order after the column. */
    private fun withoutOrder(column: String): String = column.trim().replace(ORDER, "")

    private companion object {
        val ORDER = Regex("""\s+(?i:ASC|DESC)$""")
    }
}
