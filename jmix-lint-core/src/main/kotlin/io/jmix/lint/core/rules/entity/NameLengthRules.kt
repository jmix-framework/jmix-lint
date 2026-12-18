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
import io.jmix.lint.core.jmix.isJmixEntity

/**
 * Studio's message, with the lengths and the data store added: in jmix-lint the limit comes from
 * `jmixLint { dbNameLengths }`, not from Studio's data store settings.
 */
internal fun nameLengthMessage(kind: String, name: String, limit: Int, dataStore: String): String =
    "The length of the $kind name is greater than the selected database identifiers length mode setting " +
        "(${name.length} > $limit, data store '$dataStore')"

class TableNameLengthRule : Rule {

    override val info = RuleInfo(
        id = "JmixTableNameLength",
        name = "Table name is too long",
        description = "Reports a @Table name longer than the database of the entity's data store accepts. " +
            "The limit is set per data store with jmixLint { dbNameLengths }; 63 by default, as in Studio.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity }
            .mapNotNull { entity ->
                val dataStore = entity.dataStoreName ?: return@mapNotNull null
                val limit = context.dbNameLengthLimit(dataStore) ?: return@mapNotNull null
                val name = entity.annotation(*Jpa.TABLE)?.string("name")?.takeIf { it.length > limit } ?: return@mapNotNull null
                finding(nameLengthMessage("table", name, limit, dataStore), context.locateString(entity, name), entity.displayName)
            }
}

class IndexNameLengthRule : Rule {

    override val info = RuleInfo(
        id = "JmixIndexNameLength",
        name = "Index name is too long",
        description = "Reports an @Index or @UniqueConstraint name in @Table longer than the database of the " +
            "entity's data store accepts. The limit is set per data store with jmixLint { dbNameLengths }; 63 " +
            "by default, as in Studio.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity }
            .flatMap { entity ->
                val dataStore = entity.dataStoreName ?: return@flatMap emptyList()
                val limit = context.dbNameLengthLimit(dataStore) ?: return@flatMap emptyList()
                val table = entity.annotation(*Jpa.TABLE) ?: return@flatMap emptyList()
                (table.annotations("indexes") + table.annotations("uniqueConstraints"))
                    .mapNotNull { it.string("name") }
                    .filter { it.length > limit }
                    .map { name ->
                        finding(
                            nameLengthMessage("index", name, limit, dataStore),
                            context.locateString(entity, name), "${entity.displayName}@index:$name",
                        )
                    }
            }
}
