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
import io.jmix.lint.core.bytecode.MemberInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.bytecode.ProjectClasses

/** An attribute of an entity in Studio's model: a field, or a getter annotated with @JmixProperty. */
class EntityAttribute(val name: String, val member: MemberInfo, val typeName: String) {
    val isId: Boolean
        get() = member.hasAnnotation(*Jpa.ID, *Jpa.EMBEDDED_ID, Jmix.JMIX_ID)

    override fun toString(): String = member.displayName
}

/** The superclass, if it is a Jmix entity (Studio's `Entity.parent`). */
fun ProjectClasses.parentEntity(entity: ClassInfo): ClassInfo? =
    entity.superclassName?.let(::find)?.takeIf { it.isJmixEntity }

/** Attributes of the entity and of its parent entities, the farthest first, as Studio lists them. */
fun ProjectClasses.allAttributes(entity: ClassInfo): List<EntityAttribute> {
    val chain = generateSequence(entity) { parentEntity(it) }.take(MAX_INHERITANCE_DEPTH).toList()
    return chain.reversed().flatMap { it.ownAttributes }
}

/**
 * The entity's own attributes in Studio's model (`EntityCacheProvider.getAttributes`): persistent fields,
 * that is fields of a JPA entity, embeddable or mapped superclass without JPA's @Transient, unless they
 * have the `transient` modifier or are final in a Java class (a Kotlin `val` is an attribute); other
 * non-final fields, unless `annotatedPropertiesOnly` asks for @JmixProperty or JPA's @Transient excludes
 * them; and getters annotated with @JmixProperty.
 */
val ClassInfo.ownAttributes: List<EntityAttribute>
    get() {
        val annotatedOnly = annotation(Jmix.JMIX_ENTITY)?.boolean("annotatedPropertiesOnly") == true
        val jpaMapped = !isDtoEntity
        val fields = fields
            .filter { !it.isStatic && !it.name.startsWith("__") && '$' !in it.name }
            .filter { field ->
                val metaProperty = field.hasAnnotation(Jmix.JMIX_PROPERTY)
                val jpaTransient = field.hasAnnotation(*Jpa.TRANSIENT)
                when {
                    jpaMapped && !jpaTransient -> !field.isTransient && !(field.isFinal && !isKotlin)
                    field.isFinal -> false
                    annotatedOnly && field.annotations.isEmpty() -> false
                    jpaMapped && jpaTransient && !metaProperty -> false
                    else -> !annotatedOnly || metaProperty
                }
            }
            .map { EntityAttribute(it.name, it, it.typeName) }
        val fieldNames = fields.map { it.name }.toSet()
        val getters = methods
            .filter { it.hasAnnotation(Jmix.JMIX_PROPERTY) && it.name.startsWith("get") && it.name.length > 3 }
            .filter { it.returnTypeName != "void" }
            .map { EntityAttribute(propertyName(it), it, it.returnTypeName) }
            .filter { it.name !in fieldNames }
            .distinctBy { it.name }
        return fields + getters
    }

/** `getName` → `name`, `getURL` → `URL`, as `java.beans.Introspector.decapitalize`. */
private fun propertyName(getter: MethodInfo): String {
    val name = getter.name.substring(3)
    return if (name.length > 1 && name[0].isUpperCase() && name[1].isUpperCase()) name else name.replaceFirstChar { it.lowercaseChar() }
}

/** Inheritance chains are followed this deep at most, so a broken class hierarchy can't loop. */
internal const val MAX_INHERITANCE_DEPTH = 32
