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

/** The identifier field (`@Id`, `@EmbeddedId` or `@JmixId`), declared or inherited. */
fun ProjectClasses.idField(entity: ClassInfo): FieldInfo? =
    (listOf(entity) + superclasses(entity)).flatMap { it.fields }
        .firstOrNull { it.hasAnnotation(*Jpa.ID, *Jpa.EMBEDDED_ID, Jmix.JMIX_ID) }
