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

/** The fetch plans Jmix defines for every entity. */
object BuiltInFetchPlans {
    const val BASE = "_base"
    const val INSTANCE_NAME = "_instance_name"
    const val LOCAL = "_local"

    /** In the order Studio lists them (`EntityCacheProvider.getFetchPlans`). */
    val NAMES = listOf(BASE, INSTANCE_NAME, LOCAL)
}

/**
 * The entity that a fetch plan or data container names (Studio's `EntitySearch.find`): by class, which must
 * be a Jmix entity, else by entity name among the entities of the module.
 */
class EntityLookup(private val classes: ProjectClasses) {
    private val byEntityName: Map<String, ClassInfo> by lazy {
        classes.projectClasses.filter { it.isJmixEntity }.groupBy { it.entityName }.mapValues { it.value.first() }
    }

    fun find(className: String?, entityName: String?): ClassInfo? = when {
        className != null -> classes.find(className)?.takeIf { it.isJmixEntity }
        entityName != null -> byEntityName[entityName]
        else -> null
    }
}

/**
 * The entity a property of a fetch plan refers to (Studio's `EntitySearch.getPropertyReferenceClass`): the
 * type of the field with this name in the class or its superclasses, else of the public getter annotated
 * with @JmixProperty; of a type with one type argument, such as a collection, the argument. Null if that
 * isn't a Jmix entity, or there is no such property.
 */
fun ProjectClasses.propertyReferenceClass(entity: ClassInfo, name: String): ClassInfo? =
    propertyType(entity, name)?.elementName?.let(::find)?.takeIf { it.isJmixEntity }

/** The declared type of a property and its type arguments; the upper bound of a `? extends` wildcard, null for another. */
class PropertyType(val name: String, val arguments: List<String?>) {
    /** The type argument of a type with exactly one, such as a collection's element type; else the type itself. */
    val elementName: String?
        get() = singleTypeArgumentOr(arguments, name)
}

/**
 * The type of the property as Studio's `EntityUtil.getActualProperty` finds it: the field with this name in
 * the class or its superclasses, else the public getter annotated with @JmixProperty. Null if there is none.
 */
fun ProjectClasses.propertyType(entity: ClassInfo, name: String): PropertyType? {
    if (name.isBlank()) return null
    val hierarchy = listOf(entity) + superclasses(entity)
    val field = hierarchy.firstNotNullOfOrNull { type -> type.fields.firstOrNull { it.name == name } }
    if (field != null) return PropertyType(field.typeName, field.typeArgumentNames)
    val getterName = "get" + capitalizeJavaBean(name)
    val getter = hierarchy.firstNotNullOfOrNull { type ->
        type.methods.firstOrNull { it.name == getterName && it.isPublic && !it.isStatic && it.hasAnnotation(Jmix.JMIX_PROPERTY) }
    } ?: return null
    return PropertyType(getter.returnTypeName, getter.returnTypeArgumentNames)
}

/**
 * Property names of a fetch plan that Jmix defines for every entity, as Studio models them
 * (`FetchPlanController`); null for another name:
 *
 * - `_local`: the attributes, inherited ones included, of a known datatype or enum that are persistent (any
 *   attribute of a DTO entity), but not the id;
 * - `_instance_name`: the attributes of the instance name;
 * - `_base`: both, and the embedded attributes.
 */
fun ProjectClasses.builtInFetchPlan(entity: ClassInfo, name: String): Set<String>? = when (name) {
    BuiltInFetchPlans.LOCAL -> localProperties(entity)
    BuiltInFetchPlans.INSTANCE_NAME -> instanceNameProperties(entity)
    BuiltInFetchPlans.BASE -> instanceNameProperties(entity) + localProperties(entity) +
        allAttributes(entity).filter { isEmbeddedAttribute(it) }.map { it.name }
    else -> null
}

private fun ProjectClasses.instanceNameProperties(entity: ClassInfo): Set<String> =
    instanceNameAttributes(entity).map { it.name }.toSet()

private fun ProjectClasses.localProperties(entity: ClassInfo): Set<String> {
    val dto = entity.isDtoEntity
    val datatypes by lazy { projectDatatypes() }
    return allAttributes(entity)
        .filter { (dto || it.isPersistent) && !it.isId && isLocalDatatype(it) { datatypes } }
        .map { it.name }
        .toSet()
}

/** A field without JPA's @Transient in a class that JPA maps (Studio's `AttributeUtil.isPersistent`). */
internal val EntityAttribute.isPersistent: Boolean
    get() = member is FieldInfo && !member.hasAnnotation(*Jpa.TRANSIENT) && !member.declaringClass.isDtoEntity

/**
 * A value of a datatype or enum that Studio knows, as its `AttributeUtil.getMappingType` and datatypes
 * decide: not a reference, an embedded value, a collection or an element collection.
 */
private fun ProjectClasses.isLocalDatatype(attribute: EntityAttribute, datatypes: () -> Set<String>): Boolean {
    val type = attribute.typeName
    if (type in PRIMITIVE_DATATYPES) return true
    if (attribute.member.hasAnnotation(*Jpa.ELEMENT_COLLECTION)) return false
    val referenced = referencedTypeName(attribute)?.let(::find)
    if (referenced != null && (referenced.isJmixEntity || referenced.isEmbeddable)) return false
    val collection = type in COLLECTION_TYPES
    if (referenced != null && referenced.isEnum) return !collection
    if (collection) return false
    return type in BASIC_DATATYPES || type == Jmix.FILE_REF || type in datatypes()
}

/** An embeddable value, or an entity marked @JmixEmbedded (Studio's mapping type `EMBEDDED`). */
private fun ProjectClasses.isEmbeddedAttribute(attribute: EntityAttribute): Boolean {
    if (attribute.typeName in PRIMITIVE_DATATYPES || attribute.member.hasAnnotation(*Jpa.ELEMENT_COLLECTION)) return false
    val referenced = referencedTypeName(attribute)?.let(::find) ?: return false
    return referenced.isEmbeddable || (referenced.isJmixEntity && attribute.member.hasAnnotation(Jmix.JMIX_EMBEDDED))
}

/** The type an attribute refers to: the type itself if it is an entity, else its only type argument. */
private fun ProjectClasses.referencedTypeName(attribute: EntityAttribute): String? {
    if (find(attribute.typeName)?.isJmixEntity == true) return attribute.typeName
    val arguments = when (val member = attribute.member) {
        is FieldInfo -> member.typeArgumentNames
        is MethodInfo -> member.returnTypeArgumentNames
    }
    return singleTypeArgumentOr(arguments, attribute.typeName)
}

/** Java classes of the datatypes the module defines with @DatatypeDef. */
private fun ProjectClasses.projectDatatypes(): Set<String> =
    projectClasses.mapNotNull { it.annotation(Jmix.DATATYPE_DEF)?.className("javaClass") }.toSet()

private fun singleTypeArgumentOr(arguments: List<String?>, typeName: String): String? =
    if (arguments.size == 1) arguments[0] else typeName

/** `name` → `Name`, but `aB` stays `aB`, as IntelliJ's `StringUtil.capitalizeWithJavaBeanConvention`. */
private fun capitalizeJavaBean(name: String): String =
    if (name.length > 1 && name[1].isUpperCase()) name else name.replaceFirstChar { it.uppercaseChar() }

private val PRIMITIVE_DATATYPES = setOf("boolean", "byte", "char", "short", "int", "long", "float", "double", "byte[]", "char[]")

/** Studio's `Datatypes.BasicDatatype` other than primitives. */
private val BASIC_DATATYPES = setOf(
    "java.lang.Boolean", "java.lang.Byte", "java.lang.Character", "java.lang.Class", "java.lang.Double",
    "java.lang.String", "java.lang.Short", "java.lang.Integer", "java.lang.Long", "java.lang.Float",
    "java.lang.Byte[]", "java.lang.Character[]", "java.math.BigDecimal", "java.math.BigInteger",
    "java.time.Duration", "java.time.Instant", "java.time.LocalDateTime", "java.time.LocalDate", "java.time.LocalTime",
    "java.time.OffsetDateTime", "java.time.OffsetTime", "java.time.ZonedDateTime", "java.util.Date", "java.util.Calendar",
    "java.sql.Date", "java.sql.Time", "java.sql.Timestamp", "java.util.TimeZone", "java.sql.Blob", "java.sql.Clob",
    "java.sql.NClob", "java.util.Locale", "java.util.Currency", "java.util.UUID", "java.net.URL", "java.net.URI",
    "org.geolatte.geom.Geometry", "com.vividsolutions.jts.geom.Geometry",
)
