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
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.allMembers
import io.jmix.lint.core.jmix.isEmbeddable
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.isJpaEntity
import io.jmix.lint.core.jmix.isMappedSuperclass

class EntityIdMissingRule : Rule {

    override val info = RuleInfo(
        id = "JmixEntityIdMissing",
        name = "Entity has no id attribute",
        description = "Reports an entity without a primary key attribute (@Id, @EmbeddedId or @JmixId), " +
            "neither declared nor inherited. Mapped superclasses and embeddables are not checked.",
        defaultSeverity = Severity.ERROR,
    )

    private val idAnnotations = arrayOf(*Jpa.ID, *Jpa.EMBEDDED_ID, Jmix.JMIX_ID)

    override fun check(context: LintContext): List<Finding> {
        val entities = context.classes.projectClasses.filter { it.isJmixEntity && !it.isMappedSuperclass && !it.isEmbeddable }
        return entities
            .filter { entity -> context.classes.allMembers(entity).none { it.hasAnnotation(*idAnnotations) } }
            .map { entity ->
                // EclipseLink: "Entity class has no primary key specified", when the application starts. A DTO entity
                // works without one, but data components can't tell its instances apart.
                finding(
                    "Entity has no id attribute",
                    context.locate(entity),
                    entity.displayName,
                    if (entity.isJpaEntity) Severity.ERROR else Severity.WARNING,
                    hint(context, entity, entities),
                )
            }
    }

    /** The id of another entity of the module of the same kind, JPA or DTO, else Jmix's usual one. */
    private fun hint(context: LintContext, entity: ClassInfo, entities: List<ClassInfo>): String {
        // The nearest one: of the same package first
        val example = entities.asSequence()
            .filter { it !== entity && it.isJpaEntity == entity.isJpaEntity }
            .sortedByDescending { it.packageName.commonPrefixWith(entity.packageName).length }
            .mapNotNull { other -> other.fields.firstOrNull { it.hasAnnotation(*idAnnotations) }?.let { other to it } }
            .firstOrNull()
        if (example != null) {
            val (other, field) = example
            val annotations = field.annotations.filter { it.typeName in HINT_ANNOTATIONS }.joinToString(" ") { annotation ->
                val column = annotation.string("name")?.takeIf { annotation.typeName in Jpa.COLUMN }
                "@${annotation.shortName}" + (column?.let { "(name = \"$it\")" } ?: "")
            }
            return "Declare an id as `${other.displayName}` does: `$annotations ${Hints.className(field.typeName).substringAfterLast('.')} ${field.name}`."
        }
        return if (entity.isJpaEntity) {
            "Declare an id, such as `@JmixGeneratedValue @Id @Column(name = \"ID\", nullable = false) private UUID id;`."
        } else {
            "Declare an id, such as `@JmixGeneratedValue @JmixId private UUID id;`."
        }
    }

    private companion object {
        val HINT_ANNOTATIONS = setOf(*Jpa.ID, *Jpa.EMBEDDED_ID, Jmix.JMIX_ID, Jmix.JMIX_GENERATED_VALUE, *Jpa.COLUMN)
    }
}
