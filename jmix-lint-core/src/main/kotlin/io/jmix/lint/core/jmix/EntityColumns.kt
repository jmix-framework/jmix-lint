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

import io.jmix.lint.core.bytecode.Annotated
import io.jmix.lint.core.bytecode.AnnotationInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.bytecode.ProjectClasses

/**
 * Names of the columns of an entity's table, as Studio's DDL generation sees them
 * (`LiquibaseGeneratorManager.getTableAttributes`), each attribute's columns as Studio's entity model gives
 * them (`Entity.getColumnNames`, then `getJoinColumns`):
 *
 * - an `@AttributeOverride` of the entity or of a parent entity;
 * - for the identifier of a `JOINED` subclass, its `@PrimaryKeyJoinColumn`; for an `@EmbeddedId`, the
 *   columns of the embeddable;
 * - the name in `@Column` or `@JoinColumn`, else the default name of an attribute that maps to a column
 *   (see [defaultColumnName]);
 * - else the names in `@JoinColumns`;
 * - for an `@Embedded` attribute, the columns of the embeddable (Studio's `IndexOfMissingColumnInspection`
 *   adds them).
 *
 * The attributes are those of the entity and its parent entities, inherited ones first. For a subclass in a
 * `JOINED` hierarchy, only its own, those of the mapped superclasses right above it (and of the entity it
 * replaces, with `@ReplaceEntity`) and the identifier: the others are in its parents' tables. For the root of a
 * `SINGLE_TABLE` hierarchy, also those of the module's entities that extend it. To-many references have no
 * column in the table. The join columns of the unidirectional `@OneToMany` references of the module's entities
 * to the entity are in its table.
 *
 * Parent entities are the superclasses that are Jmix entities, as in Studio.
 */
fun ProjectClasses.columnNames(entity: ClassInfo): List<String> {
    val chain = generateSequence(entity) { parentEntity(it) }.take(MAX_INHERITANCE_DEPTH).toList()
    val strategy = inheritanceStrategy(chain)
    val hasPersistentParent = chain.drop(1).any { it.isJpaEntity }
    val joined = strategy == "JOINED" && hasPersistentParent
    val tableClasses = if (joined) joinedTableClasses(chain) else chain
    val primaryKeyJoinColumn = entity.annotation(*Jpa.PRIMARY_KEY_JOIN_COLUMN)?.string("name")?.takeIf { it.isNotEmpty() }
    val own = attributeColumns(chain, idColumn = { primaryKeyJoinColumn.takeIf { joined } }) { owner, field ->
        owner in tableClasses || (joined && field.hasAnnotation(*Jpa.ID, *Jpa.EMBEDDED_ID))
    }
    val subclasses = if (strategy == "SINGLE_TABLE" && entity.isJpaEntity && !hasPersistentParent) {
        projectClasses
            .filter { child ->
                child.isJmixEntity && child.name != entity.name && superclasses(child).any { it.name == entity.name }
            }
            .flatMap { child -> attributeColumns(listOf(child)) { _, _ -> true } }
    } else {
        emptyList()
    }
    return own + subclasses + unidirectionalJoinColumns(entity)
}

/**
 * The columns of the attributes of [chain]'s classes, inherited ones first, with the overrides of the chain:
 * for the fields [inTable] accepts, but not to-many references or element collections, whose columns are in
 * other tables (Studio's `LiquibaseGeneratorManager.getTableAttributes`). [idColumn] gives the column of an
 * identifier when it has one of its own, as a `JOINED` subclass has.
 */
private fun ProjectClasses.attributeColumns(
    chain: List<ClassInfo>,
    idColumn: (FieldInfo) -> String? = { null },
    inTable: (ClassInfo, FieldInfo) -> Boolean,
): List<String> {
    val overrides = chain.flatMap { attributeOverrides(it.annotations(Jpa.ATTRIBUTE_OVERRIDE, Jpa.ATTRIBUTE_OVERRIDES)) }
        .distinctBy { it.first }
        .toMap()
    return chain.reversed().flatMap { owner ->
        owner.fields.filter(::isAttributeField)
            .filter { inTable(owner, it) && !it.hasAnnotation(*IN_OTHER_TABLES) }
            .flatMap { field ->
                overrides[field.name]?.let { return@flatMap listOf(it) }
                if (field.hasAnnotation(*Jpa.ID, *Jpa.EMBEDDED_ID)) {
                    idColumn(field)?.let { return@flatMap listOf(it) }
                    if (field.hasAnnotation(*Jpa.EMBEDDED_ID)) return@flatMap embeddedColumns(field)
                }
                if (field.hasAnnotation(*Jpa.EMBEDDED)) return@flatMap embeddedColumns(field)
                columnName(owner, field)?.let { return@flatMap listOf(it) }
                field.annotation(*Jpa.JOIN_COLUMNS)?.annotations("value").orEmpty().mapNotNull { it.string("name") }
            }
    }
}

/**
 * The classes of a `JOINED` subclass's chain whose attributes are in its table (Studio's
 * `getMappedSuperClassAttributes` and `getAttributesOfReplacedParent`): the subclass, the mapped superclasses
 * right above it, and with `@ReplaceEntity` the entity it replaces and the mapped superclasses right above that.
 */
private fun joinedTableClasses(chain: List<ClassInfo>): Set<ClassInfo> {
    fun withMappedSuperclasses(from: Int): List<ClassInfo> =
        listOf(chain[from]) + chain.drop(from + 1).takeWhile { it.isMappedSuperclass }
    val own = withMappedSuperclasses(0)
    val replaces = chain.first().hasAnnotation(Jmix.REPLACE_ENTITY) && chain.size > 1
    val replaced = if (replaces) withMappedSuperclasses(1) else emptyList()
    return (own + replaced).toSet()
}

/**
 * The join columns of the module's entities' unidirectional `@OneToMany` references to [entity], in its table
 * (Studio's `LiquibaseGeneratorManager.getUnidirectionalO2MAttributes`): those without `mappedBy` that name
 * their `@JoinColumn`.
 */
private fun ProjectClasses.unidirectionalJoinColumns(entity: ClassInfo): List<String> =
    projectClasses.filter { it.isJmixEntity }.flatMap { owner ->
        owner.fields.filter(::isAttributeField).mapNotNull { field ->
            val oneToMany = field.annotation(*Jpa.ONE_TO_MANY) ?: return@mapNotNull null
            if (oneToMany.string(Jpa.MAPPED_BY)?.isNotEmpty() == true) return@mapNotNull null
            val target = oneToMany.className("targetEntity") ?: field.typeArgumentNames.firstOrNull()
            if (target != entity.name) return@mapNotNull null
            field.annotation(*Jpa.JOIN_COLUMN)?.string("name")?.takeIf { it.isNotBlank() }?.let(::trimQuotes)
        }
    }

/**
 * The column of a basic attribute or a to-one reference: the name in `@Column` or `@JoinColumn`, else the
 * default name. Null if the attribute maps to no column of its own (Studio's `getColumnNameValue`).
 */
private fun ProjectClasses.columnName(owner: ClassInfo, field: FieldInfo): String? {
    if (!field.hasAnnotation(*Jpa.COLUMN, *Jpa.JOIN_COLUMN) && !mayHaveColumn(owner, field)) return null
    val declared = field.annotation(*Jpa.COLUMN)?.string("name") ?: field.annotation(*Jpa.JOIN_COLUMN)?.string("name")
    val name = declared?.takeIf { it.isNotBlank() } ?: defaultColumnName(field) ?: return null
    return trimQuotes(name)
}

/** Studio's `isPotentiallyHaveColumn`: an attribute that JPA maps to a column unless told otherwise. */
private fun ProjectClasses.mayHaveColumn(owner: ClassInfo, field: FieldInfo): Boolean {
    // A Kotlin `val` is a final field too, and still a column
    if (field.isStatic || field.isTransient || (field.isFinal && !owner.isKotlin)) return false
    if (field.annotation(*Jpa.ONE_TO_ONE)?.string(Jpa.MAPPED_BY)?.isNotEmpty() == true) return false
    val noColumn = arrayOf(
        *Jpa.ONE_TO_MANY, *Jpa.MANY_TO_MANY, *Jpa.TRANSIENT, *Jpa.EMBEDDED_ID, *Jpa.EMBEDDED,
        *Jpa.ATTRIBUTE_OVERRIDES, *Jpa.ASSOCIATION_OVERRIDES,
    )
    if (field.hasAnnotation(*noColumn)) return false
    if (field.hasAnnotation(*Jpa.ELEMENT_COLLECTION)) {
        // Only a collection of basic values or enums has a column; one of embeddables has several. An entity's
        // element collections don't get here (attributeColumns), an embeddable's do, as in Studio
        val element = field.typeArgumentNames.firstOrNull()?.let(::find) ?: return true
        return element.isEnum || !(element.isJmixEntity || element.isEmbeddable)
    }
    return true
}

/**
 * Studio's default column name (`EntityDesignHelper.generateAttributeColumnName` as the entity model calls
 * it): the attribute name as it is, `<name>_ID` for an owned to-one reference (`<name>_<ID ATTRIBUTE>` if
 * the referenced entity has a String identifier, none for an embedded one), with `_` appended to an SQL
 * reserved word. Null for a to-many reference.
 */
private fun ProjectClasses.defaultColumnName(field: FieldInfo): String? {
    val oneToOne = field.annotation(*Jpa.ONE_TO_ONE)
    val toOne = oneToOne != null || field.hasAnnotation(*Jpa.MANY_TO_ONE, *Jpa.JOIN_COLUMN)
    val column = when {
        field.hasAnnotation(*Jpa.ONE_TO_MANY, *Jpa.MANY_TO_MANY) -> return null
        toOne -> {
            if (oneToOne?.string(Jpa.MAPPED_BY)?.isNotEmpty() == true) return null
            val referenced = (field.annotation(*Jpa.MANY_TO_ONE, *Jpa.ONE_TO_ONE)?.className("targetEntity") ?: field.typeName)
                .let(::find)
            val id = referenced?.let(::idField)
            val postfix = when {
                id == null -> "ID"
                id.hasAnnotation(*Jpa.EMBEDDED_ID) -> return null
                id.typeName == "java.lang.String" -> id.name.uppercase()
                else -> "ID"
            }
            "${field.name}_$postfix"
        }
        // A reference without a cardinality annotation isn't mapped by Studio's model
        find(field.typeName)?.let { it.isJpaEntity || it.isDtoEntity } == true -> return null
        else -> field.name
    }
    return if (column.uppercase() in ReservedWords.SQL) column + "_" else column
}

/**
 * Columns of an `@Embedded` or `@EmbeddedId` attribute: the embeddable's, nested embedded attributes included,
 * with overrides (Studio's `EntityDesignHelper.resolveEmbeddedAttributes`).
 *
 * @param outer the embedded attributes that contain [field], innermost first
 */
private fun ProjectClasses.embeddedColumns(field: FieldInfo, outer: List<FieldInfo> = emptyList()): List<String> {
    val embeddable = find(field.typeName) ?: return emptyList()
    val hierarchy = listOf(field) + outer
    return embeddable.fields.filter(::isAttributeField).flatMap { attribute ->
        if (attribute.hasAnnotation(*Jpa.EMBEDDED)) {
            return@flatMap if (hierarchy.size < MAX_INHERITANCE_DEPTH) embeddedColumns(attribute, hierarchy) else emptyList()
        }
        listOfNotNull(overrideColumn(hierarchy, attribute.name) ?: columnName(embeddable, attribute))
    }
}

/**
 * The column an override of the embedded attributes gives the attribute: `city` on the innermost one,
 * `address.city` on the one that contains it, and so on. The outermost override wins, as in Studio. An
 * `@AttributeOverride` gives a column, an `@AssociationOverride` the first of its join columns.
 */
private fun overrideColumn(hierarchy: List<FieldInfo>, attributeName: String): String? {
    var name = attributeName
    var column: String? = null
    for (embedded in hierarchy) {
        val overrides = attributeOverrides(embedded.annotations(Jpa.ATTRIBUTE_OVERRIDE, Jpa.ATTRIBUTE_OVERRIDES)) +
            associationOverrides(embedded.annotations(Jpa.ASSOCIATION_OVERRIDE, Jpa.ASSOCIATION_OVERRIDES))
        overrides.firstOrNull { it.first == name }?.let { column = it.second }
        name = "${embedded.name}.$name"
    }
    return column
}

/** `@AssociationOverride(name, joinColumns = @JoinColumn(name))`, alone or in `@AssociationOverrides`. */
private fun associationOverrides(annotations: List<AnnotationInfo>): List<Pair<String, String>> =
    annotations.mapNotNull { override ->
        val name = override.string("name") ?: return@mapNotNull null
        val column = override.annotations("joinColumns").firstOrNull()?.string("name")?.takeIf { it.isNotBlank() }
            ?: return@mapNotNull null
        name to trimQuotes(column)
    }

/** `@AttributeOverride(name, column = @Column(name))`, alone or in `@AttributeOverrides`. */
private fun attributeOverrides(annotations: List<AnnotationInfo>): List<Pair<String, String>> =
    annotations.mapNotNull { override ->
        val name = override.string("name") ?: return@mapNotNull null
        val column = override.annotations("column").firstOrNull()?.string("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        name to trimQuotes(column)
    }

private fun Annotated.annotations(
    single: Array<String>,
    container: Array<String>,
): List<AnnotationInfo> =
    listOfNotNull(annotation(*single)) + annotation(*container)?.annotations("value").orEmpty()

/**
 * The discriminator column in the entity's table, if Studio's model gives it one
 * (`EntityDesignHelper.mustHaveDiscriminator`): the entity is the root of its hierarchy (no parent entity is
 * a JPA entity), and either its inheritance strategy is `JOINED` and it declares `@DiscriminatorColumn` or
 * the project doesn't use Hibernate, or the strategy is `SINGLE_TABLE` and it declares one or has a JPA
 * entity among the module's classes that extends it. The strategy is that of the nearest `@Inheritance`,
 * `SINGLE_TABLE` by default. The name is `DTYPE` unless declared.
 */
fun ProjectClasses.discriminatorColumn(entity: ClassInfo): String? {
    val chain = generateSequence(entity) { parentEntity(it) }.take(MAX_INHERITANCE_DEPTH).toList()
    if (!entity.isJpaEntity || chain.drop(1).any { it.isJpaEntity }) return null
    val declared = entity.annotation(*Jpa.DISCRIMINATOR_COLUMN)
    val strategy = chain.firstOrNull { it.hasAnnotation(*Jpa.INHERITANCE) }
        ?.annotation(*Jpa.INHERITANCE)?.enumConstant("strategy") ?: "SINGLE_TABLE"
    val hasDiscriminator = when (strategy) {
        "JOINED" -> declared != null || find(HIBERNATE_PERSISTENCE_PROVIDER) == null
        "SINGLE_TABLE" -> declared != null || projectClasses.any { child ->
            child.isJpaEntity && child.name != entity.name && superclasses(child).any { it.name == entity.name }
        }
        else -> false
    }
    if (!hasDiscriminator) return null
    return declared?.string("name")?.takeIf { it.isNotBlank() } ?: Jpa.DEFAULT_DISCRIMINATOR_COLUMN
}

/** Attributes whose columns are in other tables: to-many references and element collections. */
private val IN_OTHER_TABLES = arrayOf(*Jpa.ONE_TO_MANY, *Jpa.MANY_TO_MANY, *Jpa.ELEMENT_COLLECTION)

private const val HIBERNATE_PERSISTENCE_PROVIDER = "org.hibernate.jpa.HibernatePersistenceProvider"

/** The strategy of the topmost `@Inheritance` in the hierarchy; JPA's default is `SINGLE_TABLE`. */
private fun inheritanceStrategy(chain: List<ClassInfo>): String =
    chain.lastOrNull { it.hasAnnotation(*Jpa.INHERITANCE) }?.annotation(*Jpa.INHERITANCE)?.enumConstant("strategy") ?: "SINGLE_TABLE"

private fun isAttributeField(field: FieldInfo): Boolean = !field.isStatic && !field.name.startsWith("__") && '$' !in field.name

/** Studio's `DbIdentifierHelper.trimEscapeQuotes`: a quoted identifier without its quotes. */
internal fun trimQuotes(name: String): String {
    val unescaped = name.replace("\\\"", "\"")
    return when {
        unescaped.length >= 2 && unescaped.first() == '"' && unescaped.last() == '"' -> unescaped.substring(1, unescaped.length - 1)
        unescaped.length >= 2 && unescaped.first() == '`' && unescaped.last() == '`' -> unescaped.substring(1, unescaped.length - 1)
        unescaped.length >= 2 && unescaped.first() == '[' && unescaped.last() == ']' -> unescaped.substring(1, unescaped.length - 1)
        else -> unescaped
    }
}
