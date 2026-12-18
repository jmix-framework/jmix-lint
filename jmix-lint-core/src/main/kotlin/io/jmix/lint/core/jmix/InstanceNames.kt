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
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.bytecode.ProjectClasses

/** An entity's own instance name, as Studio's `InstanceName` models it. */
sealed interface InstanceNameDeclaration {

    /** The attributes the instance name is made of. */
    val attributes: List<EntityAttribute>

    /** An attribute annotated with @InstanceName. */
    class Attribute(val attribute: EntityAttribute) : InstanceNameDeclaration {
        override val attributes: List<EntityAttribute>
            get() = listOf(attribute)
    }

    /**
     * A method annotated with @InstanceName. Its attributes are the values of its @DependsOnProperties
     * that name an attribute of the same class; paths and inherited attributes are left out, as in Studio.
     */
    class Method(val method: MethodInfo, override val attributes: List<EntityAttribute>) : InstanceNameDeclaration
}

/**
 * The instance name the entity declares itself (Studio's `JmixEntity.instanceName`): its first attribute
 * annotated with @InstanceName, else its first method annotated with it; null if there is none.
 */
val ClassInfo.ownInstanceName: InstanceNameDeclaration?
    get() {
        val attributes = ownAttributes
        attributes.firstOrNull { it.member.hasAnnotation(Jmix.INSTANCE_NAME) }
            ?.let { return InstanceNameDeclaration.Attribute(it) }
        val method = methods.firstOrNull { it.hasAnnotation(Jmix.INSTANCE_NAME) } ?: return null
        val byName = attributes.associateBy { it.name }
        val related = method.annotation(Jmix.DEPENDS_ON_PROPERTIES)?.strings("value").orEmpty().mapNotNull { byName[it] }
        return InstanceNameDeclaration.Method(method, related)
    }

/**
 * The attributes of the entity's instance name: its own, else those of the nearest parent entity that
 * declares one (Studio's `EntityDesignHelper.getInstanceNameAttributes(entity, true)`).
 */
fun ProjectClasses.instanceNameAttributes(entity: ClassInfo): List<EntityAttribute> =
    generateSequence(entity) { parentEntity(it) }
        .take(MAX_INHERITANCE_DEPTH)
        .firstNotNullOfOrNull { it.ownInstanceName }
        ?.attributes
        .orEmpty()

/**
 * The entity an attribute refers to, with whether it is embedded; null for an attribute that isn't a
 * reference to a Jmix entity. A collection refers to the entity of its elements.
 */
fun ProjectClasses.referencedEntity(attribute: EntityAttribute): ReferencedEntity? {
    val elementTypeName = (attribute.member as? FieldInfo)
        ?.takeIf { attribute.typeName in COLLECTION_TYPES }
        ?.typeArgumentNames?.singleOrNull()
    val entity = find(elementTypeName ?: attribute.typeName)?.takeIf { it.isJmixEntity } ?: return null
    val embedded = entity.isEmbeddable || attribute.member.hasAnnotation(*Jpa.EMBEDDED, *Jpa.EMBEDDED_ID)
    return ReferencedEntity(entity, embedded)
}

class ReferencedEntity(val entity: ClassInfo, val embedded: Boolean)

internal val COLLECTION_TYPES = setOf(
    "java.util.Collection", "java.util.List", "java.util.Set", "java.util.SortedSet", "java.util.NavigableSet",
    "java.util.ArrayList", "java.util.LinkedList", "java.util.HashSet", "java.util.LinkedHashSet", "java.util.TreeSet",
)
