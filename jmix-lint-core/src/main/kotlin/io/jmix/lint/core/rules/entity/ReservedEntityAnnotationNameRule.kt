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
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.ReservedWords

class ReservedEntityAnnotationNameRule : Rule {

    override val info = RuleInfo(
        id = "JmixReservedEntityAnnotationName",
        name = "Reserved word used as entity or table name",
        description = "Reports an SQL reserved word as a @Table name and a JPQL reserved word as an @Entity " +
            "name. The SQL words are those of all databases Studio knows, so the name is safe on any of them.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val tablePrefix by lazy { commonPrefix(context.classes.projectClasses.mapNotNull { it.annotation(*Jpa.TABLE)?.string("name") }) }
        val entityPrefix by lazy { commonPrefix(context.classes.projectClasses.mapNotNull { it.annotation(*Jpa.ENTITY)?.string("name") }) }
        return context.classes.projectClasses.flatMap { entity ->
            listOfNotNull(
                problem(context, entity, Jpa.TABLE, ReservedWords.SQL, { tablePrefix }, "_") {
                    "SQL reserved word \"$it\" cannot be used as a table name"
                },
                problem(context, entity, Jpa.ENTITY, ReservedWords.JPQL, { entityPrefix }, "_") {
                    "JPQL reserved word \"$it\" cannot be used as an entity name"
                },
            )
        }
    }

    /** The prefix most names have, as Studio prefixes them with the project's (`CRM_ORDER`, `crm_Order`). */
    private fun commonPrefix(names: List<String>): String? =
        names.filter { '_' in it }.map { it.substringBefore('_') }.filter { it.isNotEmpty() }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    private fun problem(
        context: LintContext,
        entity: ClassInfo,
        annotationNames: Array<String>,
        reserved: Set<String>,
        prefix: () -> String?,
        separator: String,
        message: (String) -> String,
    ): Finding? {
        val name = entity.annotation(*annotationNames)?.string("name") ?: return null
        if (name.uppercase() !in reserved) return null
        val hint = prefix()?.let {
            // Table names are upper case, as Studio writes them
            val prefixed = if (it == it.uppercase()) name.uppercase() else name
            "Use the prefix that other names of the module have: `$it$separator$prefixed`."
        }
            ?: "Rename it, for example with a prefix, as Jmix Studio names tables and entities: `CRM_ORDER`, `crm_Order`."
        return finding(message(name), context.locateString(entity, name), entity.displayName, hint = hint)
    }
}
