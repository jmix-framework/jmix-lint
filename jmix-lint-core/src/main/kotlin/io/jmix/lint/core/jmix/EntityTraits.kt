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

package io.jmix.lint.core.jmix

import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.ProjectClasses

/**
 * The attributes of an entity trait (Studio's `EntityTrait`): an annotation and the types it is a trait
 * attribute with. Studio compares datatypes: `Integer` isn't `int`, and the date datatypes are those of
 * `JmixDatatypeManager.DATE_DATATYPES`.
 */
private class TraitAttribute(val annotations: Array<String>, val typeNames: Set<String>) {
    fun matches(attribute: EntityAttribute): Boolean =
        attribute.typeName in typeNames && attribute.member.hasAnnotation(*annotations)
}

private val STRING = setOf("java.lang.String")
private val DATE_TYPES = setOf("java.util.Date", "java.time.LocalDateTime", "java.time.LocalDate", "java.time.OffsetDateTime")

/** HasUUID, HasTenantId, Versioned, CreateAudit, ModificationAudit and SoftDelete, as Studio lists them. */
private val TRAITS: List<List<TraitAttribute>> = listOf(
    listOf(TraitAttribute(arrayOf(Jmix.JMIX_GENERATED_VALUE), setOf("java.util.UUID"))),
    listOf(TraitAttribute(arrayOf(Jmix.TENANT_ID), STRING)),
    listOf(TraitAttribute(Jpa.VERSION, setOf("java.lang.Integer"))),
    listOf(TraitAttribute(arrayOf(Spring.CREATED_BY), STRING), TraitAttribute(arrayOf(Spring.CREATED_DATE), DATE_TYPES)),
    listOf(TraitAttribute(arrayOf(Spring.LAST_MODIFIED_BY), STRING), TraitAttribute(arrayOf(Spring.LAST_MODIFIED_DATE), DATE_TYPES)),
    listOf(TraitAttribute(arrayOf(Jmix.DELETED_BY), STRING), TraitAttribute(arrayOf(Jmix.DELETED_DATE), DATE_TYPES)),
)

/**
 * True if the attribute belongs to a trait the entity has (Studio's `EntityTrait.isTraitAttribute`): a trait
 * all of whose attributes are among the entity's attributes, its parents' included.
 */
fun ProjectClasses.isTraitAttribute(entity: ClassInfo, attribute: EntityAttribute): Boolean {
    val all by lazy { allAttributes(entity) }
    return TRAITS.any { trait ->
        trait.any { it.matches(attribute) } && trait.all { traitAttribute -> all.any(traitAttribute::matches) }
    }
}
