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
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.bytecode.MemberInfo
import io.jmix.lint.core.bytecode.ProjectClasses

/** Any Jmix entity: JPA, embeddable, mapped superclass or DTO. Studio treats exactly these as entities. */
val ClassInfo.isJmixEntity: Boolean
    get() = hasAnnotation(Jmix.JMIX_ENTITY)

val ClassInfo.isJpaEntity: Boolean
    get() = hasAnnotation(*Jpa.ENTITY)

val ClassInfo.isEmbeddable: Boolean
    get() = hasAnnotation(*Jpa.EMBEDDABLE)

val ClassInfo.isMappedSuperclass: Boolean
    get() = hasAnnotation(*Jpa.MAPPED_SUPERCLASS)

/** A Jmix entity that isn't stored by JPA. */
val ClassInfo.isDtoEntity: Boolean
    get() = isJmixEntity && !isJpaEntity && !isEmbeddable && !isMappedSuperclass

/** Declared fields and methods. */
val ClassInfo.members: List<MemberInfo>
    get() = fields + methods

/** Declared members of the class and of all its superclasses that can be found. */
fun ProjectClasses.allMembers(classInfo: ClassInfo): List<MemberInfo> =
    (listOf(classInfo) + superclasses(classInfo)).flatMap { it.members }

/**
 * Entity name as Jmix metadata sees it: `@JmixEntity(name)`, else `@Entity(name)`, else the simple
 * class name.
 */
val ClassInfo.entityName: String
    get() = annotation(Jmix.JMIX_ENTITY)?.string("name")?.takeIf { it.isNotBlank() }
        ?: annotation(*Jpa.ENTITY)?.string("name")?.takeIf { it.isNotBlank() }
        ?: simpleName

/**
 * True if Studio treats the attribute as mandatory: an identifier, `nullable = false` on `@Column` or
 * `@JoinColumn` (also inside `@JoinColumns`), `optional = false` on `@ManyToOne` or `@OneToOne`, or
 * `@JmixProperty(mandatory = true)`. Bean Validation's `@NotNull` doesn't count, as in Studio.
 */
val MemberInfo.isMandatory: Boolean
    get() {
        if (hasAnnotation(*Jpa.ID, *Jpa.EMBEDDED_ID)) return true
        if (annotation(Jmix.JMIX_PROPERTY)?.boolean("mandatory") == true) return true
        if (listOfNotNull(annotation(*Jpa.COLUMN), annotation(*Jpa.JOIN_COLUMN)).any { it.boolean(Jpa.NULLABLE) == false }) {
            return true
        }
        listOfNotNull(annotation(*Jpa.ONE_TO_ONE), annotation(*Jpa.MANY_TO_ONE))
            .firstNotNullOfOrNull { it.boolean(Jpa.OPTIONAL) }
            ?.let { return !it }
        return annotation(*Jpa.JOIN_COLUMNS)?.annotations("value").orEmpty().any { it.boolean(Jpa.NULLABLE) == false }
    }

/**
 * The entity's data store as Studio finds it: `@Store(name)` on the class itself, else `main` for JPA
 * entities, mapped superclasses and embeddables. Null for other entities, such as DTOs.
 */
val ClassInfo.dataStoreName: String?
    get() = annotation(Jmix.STORE)?.string("name")
        ?: Jmix.MAIN_DATA_STORE.takeIf { isJpaEntity || isMappedSuperclass || isEmbeddable }

/** The identifier field (`@Id`, `@EmbeddedId` or `@JmixId`), declared or inherited. */
fun ProjectClasses.idField(entity: ClassInfo): FieldInfo? =
    (listOf(entity) + superclasses(entity)).flatMap { it.fields }
        .firstOrNull { it.hasAnnotation(*Jpa.ID, *Jpa.EMBEDDED_ID, Jmix.JMIX_ID) }
