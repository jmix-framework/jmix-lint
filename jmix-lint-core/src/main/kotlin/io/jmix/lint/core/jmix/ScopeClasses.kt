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

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.ProjectClasses
import java.nio.file.Path

/**
 * A class of the module or of its compile classpath. [isOwn] for the module's own classes; [inProjectModule] for
 * those and for the classes of other modules of the build that the module depends on, and [module] names such a
 * module (see [io.jmix.lint.core.bytecode.ClasspathIndex.IndexedClass]). [entry] is the classpath entry, null for
 * the module's own.
 */
class ScopeClass(val info: ClassInfo, val isOwn: Boolean, val inProjectModule: Boolean, val entry: Path?, val module: String? = null) {

    /** The class and where it comes from, for hints: `com.company.Customer` (module `:core`), (`addon.jar`). */
    val described: String
        get() = "`${info.displayName}`" + when {
            isOwn -> ""
            // Gradle names a module "project :core"
            module != null -> " (module `${module.removePrefix("project ")}`)"
            entry != null -> " (`${entry.fileName}`)"
            else -> ""
        }
}

/**
 * The classes annotated with [annotation] in the module and on its compile classpath, the module's own first, then
 * the classpath's in its order; each class name once. This is what Studio searches in a file's resolve scope: its
 * module, the modules it depends on and the libraries. [annotation] must be one of [CLASSPATH_INDEX_ANNOTATIONS].
 */
fun LintContext.scopeClasses(annotation: String): List<ScopeClass> {
    val own = classes.projectClasses.filter { it.hasAnnotation(annotation) }.map { ScopeClass(it, isOwn = true, inProjectModule = true, entry = null) }
    val ownNames = own.mapTo(HashSet()) { it.info.name }
    val onClasspath = classpathIndex.annotatedWith(annotation)
        .filter { it.name !in ownNames }
        .mapNotNull { indexed ->
            classes.find(indexed.name)?.let { ScopeClass(it, isOwn = false, inProjectModule = indexed.inProjectModule, entry = indexed.entry, module = indexed.module) }
        }
    return own + onClasspath
}

/** The subclasses of [className] in the module and on its compile classpath, ordered as by [scopeClasses]. */
fun LintContext.scopeSubclasses(className: String): List<ScopeClass> {
    val own = classes.projectClasses.filter { classes.extends(it, className) }.map { ScopeClass(it, isOwn = true, inProjectModule = true, entry = null) }
    val ownNames = own.mapTo(HashSet()) { it.info.name }
    val onClasspath = classpathIndex.subclassesOf(className)
        .filter { it.name !in ownNames }
        .mapNotNull { indexed ->
            classes.find(indexed.name)?.let { ScopeClass(it, isOwn = false, inProjectModule = indexed.inProjectModule, entry = indexed.entry, module = indexed.module) }
        }
    return own + onClasspath
}

/** The Jmix and JPA entities of the module and its compile classpath (see [scopeClasses]). */
fun LintContext.scopeEntities(): List<ScopeClass> =
    (listOf(Jmix.JMIX_ENTITY) + Jpa.ENTITY).flatMap(::scopeClasses).distinctBy { it.info.name }

/**
 * The table the entity has of its own, by JPA inheritance: the `name` of its `@Table`; without one, for a JPA entity
 * that isn't abstract with `TABLE_PER_CLASS`, its entity name if no parent entity is a JPA entity or the nearest
 * one's inheritance strategy is `JOINED` or `TABLE_PER_CLASS`. Null otherwise: a `SINGLE_TABLE` child is stored in
 * the table of its root, and a DTO entity has none.
 *
 * Studio's `EntityUtil.getTable` gives the same, except for an entity without `@Table` that replaces its parent
 * (`@ReplaceEntity`): it gives that one the parent's `@Table` whatever the strategy, which is wrong for `JOINED`
 * and `TABLE_PER_CLASS`. Jmix does nothing with tables for `@ReplaceEntity`; such an entity is stored like any
 * other child.
 */
fun ProjectClasses.tableName(entity: ClassInfo): String? {
    entity.annotation(*Jpa.TABLE)?.string("name")?.takeIf { it.isNotBlank() }?.let { return it }
    if (!entity.isJpaEntity) return null
    if (entity.isAbstract && strategy(entity) == TABLE_PER_CLASS) return null
    val parents = generateSequence(parentEntity(entity)) { parentEntity(it) }.take(MAX_INHERITANCE_DEPTH).toList()
    val persistentParent = parents.indexOfFirst { it.isJpaEntity }.takeIf { it >= 0 } ?: return entity.entityName
    val strategy = parents.drop(persistentParent).firstOrNull { it.hasAnnotation(*Jpa.INHERITANCE) }?.let(::strategy) ?: SINGLE_TABLE
    return entity.entityName.takeIf { strategy == JOINED || strategy == TABLE_PER_CLASS }
}

/** The strategy of the class's own `@Inheritance`, JPA's default if it doesn't name one; null without one. */
private fun strategy(classInfo: ClassInfo): String? =
    classInfo.annotation(*Jpa.INHERITANCE)?.let { it.enumConstant("strategy") ?: SINGLE_TABLE }

private const val SINGLE_TABLE = "SINGLE_TABLE"
private const val JOINED = "JOINED"
private const val TABLE_PER_CLASS = "TABLE_PER_CLASS"
