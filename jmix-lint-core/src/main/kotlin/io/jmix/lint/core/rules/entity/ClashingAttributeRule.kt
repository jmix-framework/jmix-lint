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
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.EntityAttribute
import io.jmix.lint.core.jmix.Spring
import io.jmix.lint.core.jmix.allAttributes
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.ownAttributes
import io.jmix.lint.core.jmix.parentEntity

class ClashingAttributeRule : Rule {

    override val info = RuleInfo(
        id = "ClashingAttributeInspection",
        name = "Attribute clashes with a parent class attribute",
        description = "Reports an entity attribute with the name of an attribute of a parent entity or " +
            "mapped superclass. Identifiers declared in both, and attributes of the same trait in both (such " +
            "as @Version or the audit attributes), are allowed.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            .filter { it.isJmixEntity }
            .flatMap { entity ->
                val parent = classes.parentEntity(entity) ?: return@flatMap emptyList()
                val parentAttributes = classes.allAttributes(parent)
                val parentTraits = traitsOf(parentAttributes)
                val traits = traitsOf(classes.allAttributes(entity))
                val attributes = entity.ownAttributes
                // Studio checks the fields of the class: an overridden @JmixProperty getter isn't a clash
                entity.fields.filter { '$' !in it.name }.mapNotNull { field ->
                    val parentAttribute = parentAttributes.firstOrNull { it.name == field.name } ?: return@mapNotNull null
                    val attribute = attributes.firstOrNull { it.name == field.name } ?: return@mapNotNull null
                    val bothId = attribute.isId && parentAttribute.isId
                    val bothTrait = parentTraits.any { it.includes(parentAttribute) } && traits.any { it.includes(attribute) }
                    if (bothId || bothTrait) return@mapNotNull null
                    finding(
                        "Attribute '${field.name}' conflicts with attribute with the same name in parent class '${parent.simpleName}'",
                        context.locate(field), field.displayName,
                    )
                }
            }
    }

    private fun traitsOf(attributes: List<EntityAttribute>): List<Trait> =
        TRAITS.filter { trait -> trait.attributes.all { traitAttribute -> attributes.any(traitAttribute) } }

    /** Studio's entity traits (`EntityTrait`): attributes an entity gets as a whole. */
    private class Trait(val attributes: List<(EntityAttribute) -> Boolean>) {
        fun includes(attribute: EntityAttribute): Boolean = attributes.any { it(attribute) }
    }

    private companion object {
        const val STRING = "java.lang.String"
        val INTEGER = setOf("java.lang.Integer", "int")
        val DATES = setOf(
            "java.util.Date", "java.time.LocalDate", "java.time.LocalDateTime", "java.time.OffsetDateTime",
            "java.time.LocalTime", "java.time.OffsetTime",
        )

        fun annotated(annotation: String, types: Set<String>): (EntityAttribute) -> Boolean =
            { it.member.hasAnnotation(annotation) && it.typeName in types }

        val TRAITS = listOf(
            Trait(listOf(annotated(Jmix.JMIX_GENERATED_VALUE, setOf("java.util.UUID")))),
            Trait(listOf(annotated(Jmix.TENANT_ID, setOf(STRING)))),
            Trait(listOf({ it.member.hasAnnotation(*Jpa.VERSION) && it.typeName in INTEGER })),
            Trait(listOf(annotated(Spring.CREATED_BY, setOf(STRING)), annotated(Spring.CREATED_DATE, DATES))),
            Trait(listOf(annotated(Spring.LAST_MODIFIED_BY, setOf(STRING)), annotated(Spring.LAST_MODIFIED_DATE, DATES))),
            Trait(listOf(annotated(Jmix.DELETED_BY, setOf(STRING)), annotated(Jmix.DELETED_DATE, DATES))),
        )
    }
}
