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
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.dataStoreName
import io.jmix.lint.core.jmix.isJmixEntity

class EntityColumnNameRule : Rule {

    override val info = RuleInfo(
        id = "JmixEntityColumnName",
        name = "Duplicated entity column name and discriminator column name",
        description = "Reports two writable fields of an entity with the same @Column name (element collections " +
            "and read-only copies with insertable and updatable false aside), a writable column with the name of the entity's discriminator column, and a column name " +
            "longer than the database of the entity's data store accepts (jmixLint { dbNameLengths }, 63 by " +
            "default). Only names given in @Column(name) of the class's own fields are checked.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity }
            .flatMap { entity ->
                val columns = entity.fields.mapNotNull { field ->
                    val column = field.annotation(*Jpa.COLUMN) ?: return@mapNotNull null
                    val name = column.string("name") ?: return@mapNotNull null
                    Column(field, name, isReadOnly(column), field.hasAnnotation(*Jpa.ELEMENT_COLLECTION))
                }
                // A read-only copy of a column (insertable and updatable false) is a valid JPA mapping
                val writableCounts = columns.filter { !it.isReadOnly }.groupingBy { it.name }.eachCount()
                val elementCollectionNames = columns.filter { it.isElementCollection }.map { it.name }.toSet()
                val discriminator = entity.annotation(*Jpa.DISCRIMINATOR_COLUMN)
                val discriminatorName = discriminator?.let { it.string("name") ?: Jpa.DEFAULT_DISCRIMINATOR_COLUMN }
                val className = entity.displayName
                val dataStore = entity.dataStoreName
                val limit = dataStore?.let(context::dbNameLengthLimit)
                val fieldFindings = columns.flatMap { column ->
                    listOfNotNull(
                        // EclipseLink: "Multiple writable mappings exist for the field", when the application starts
                        finding(
                            "Attribute with the column name ${column.name} not unique for class $className",
                            context.locate(column.field), column.field.displayName,
                            Severity.ERROR,
                            hint = "`" + columns.filter { it !== column && !it.isReadOnly && it.name == column.name }
                                .joinToString("`, `") { it.field.name } + "` has this column too. Give one of them " +
                                "another column, or make it read-only with `insertable = false, updatable = false`.",
                        ).takeIf {
                            !column.isReadOnly && (writableCounts[column.name] ?: 0) > 1 && column.name !in elementCollectionNames
                        },
                        finding(
                            "Attribute with the column name ${column.name} equals discriminator column name for class $className",
                            context.locate(column.field), column.field.displayName,
                            Severity.WARNING,
                        ).takeIf { !column.isReadOnly && column.name == discriminatorName },
                        finding(
                            nameLengthMessage("column", column.name, limit ?: 0, dataStore.orEmpty()),
                            context.locate(column.field), column.field.displayName,
                            Severity.WARNING,
                        ).takeIf { limit != null && column.name.length > limit },
                    )
                }
                // Studio reports at the discriminator's name, so only when it is written out
                val declaredDiscriminator = discriminator?.string("name")
                val discriminatorFinding = declaredDiscriminator
                    ?.takeIf { name -> columns.any { !it.isReadOnly && it.name == name } }
                    ?.let { name ->
                        finding(
                            "Discriminator column name equals one or more attribute with the column name $name for class $className",
                            context.locateString(entity, name), "$className@discriminator",
                            Severity.WARNING,
                        )
                    }
                fieldFindings + listOfNotNull(discriminatorFinding)
            }

    /** A column with `insertable = false` and `updatable = false` only maps a column written elsewhere. */
    private fun isReadOnly(column: AnnotationInfo): Boolean =
        column.boolean("insertable") == false && column.boolean("updatable") == false

    private class Column(
        val field: FieldInfo,
        val name: String,
        val isReadOnly: Boolean,
        val isElementCollection: Boolean,
    )
}
