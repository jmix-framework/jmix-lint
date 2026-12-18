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
import io.jmix.lint.core.Location
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.bytecode.FieldStore
import io.jmix.lint.core.bytecode.ValueSource
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.isJmixEntity

class ToManyCollectionInitializationRule : Rule {

    override val info = RuleInfo(
        id = "JmixToManyCollectionInitialization",
        name = "ToMany collection field initialization",
        description = "Reports a @OneToMany or @ManyToMany field whose initializer creates a collection " +
            "(a constructor such as new ArrayList<>(), or a kotlin.collections function such as " +
            "mutableListOf()). Use NotInstantiatedList or NotInstantiatedSet, or no initializer, so that the " +
            "collection is loaded lazily.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity }
            .flatMap { entity ->
                val toManyFields = entity.fields
                    .filter { it.hasAnnotation(*Jpa.ONE_TO_MANY, *Jpa.MANY_TO_MANY) && !it.hasAnnotation(*Jpa.TRANSIENT) }
                    .associateBy { it.name }
                if (toManyFields.isEmpty()) return@flatMap emptyList()
                entity.instructions.asSequence()
                    .filterIsInstance<FieldStore>()
                    .filter { it.methodName == "<init>" && it.ownerName == entity.name }
                    .mapNotNull { store ->
                        val field = toManyFields[store.fieldName] ?: return@mapNotNull null
                        val source = store.valueSource ?: return@mapNotNull null
                        if (!isEagerCollection(context, field, source)) return@mapNotNull null
                        if (!isInitializer(context, field, store)) return@mapNotNull null
                        finding(
                            "ToMany field '${field.name}' is initialized with an eager collection; use a NotInstantiated collection",
                            locateInitializer(context, field, source), field.displayName,
                        )
                    }
                    .toList()
            }

    /** A collection created by a constructor call or by a `kotlin.collections` function, as Studio checks. */
    private fun isEagerCollection(context: LintContext, field: FieldInfo, source: ValueSource): Boolean {
        val typeName = when (source) {
            is ValueSource.Construction -> source.className
            is ValueSource.CallResult -> source.returnTypeName.takeIf { source.ownerName.startsWith(KOTLIN_COLLECTIONS) }
        } ?: return false
        if (typeName in Jmix.NOT_INSTANTIATED_COLLECTIONS) return false
        if (typeName == LINKED_HASH_SET && field.typeName == LINKED_HASH_SET) return false
        val type = context.classes.find(typeName) ?: return false
        return context.classes.isSubtype(type, COLLECTION)
    }

    /**
     * Field initializers compile into the constructors, like assignments written in a constructor or in an
     * `init` block, which Studio doesn't report. An initializer's store is on the lines of the field's
     * declaration.
     */
    private fun isInitializer(context: LintContext, field: FieldInfo, store: FieldStore): Boolean {
        val declaration = context.sources.declaration(field) ?: return true
        val line = store.line ?: return true
        return line in declaration.startLine..declaration.endLine
    }

    /**
     * The constructor or function name in the field's initializer, as Studio highlights it. javac gives an
     * initializer the line where the declaration starts, its annotations included, so the bytecode line
     * can be off. Without the name in the source (Kotlin inlines `mutableListOf()` as `ArrayList()`), the
     * field itself.
     */
    private fun locateInitializer(context: LintContext, field: FieldInfo, source: ValueSource): Location? {
        val name = when (source) {
            is ValueSource.Construction -> source.className.substringAfterLast('.').substringAfterLast('$')
            is ValueSource.CallResult -> source.name
        }
        val declaration = context.sources.declaration(field) ?: return context.locate(field)
        val outline = context.sources.sourceFile(field.declaringClass)?.let(context.sources::outline) ?: return context.locate(field)
        return (declaration.line..declaration.endLine).firstNotNullOfOrNull { line ->
            outline.identifierColumn(line, name)?.let { column -> context.locate(field.declaringClass, line, column) }
        } ?: context.locate(field)
    }

    private companion object {
        const val COLLECTION = "java.util.Collection"
        const val LINKED_HASH_SET = "java.util.LinkedHashSet"
        const val KOTLIN_COLLECTIONS = "kotlin.collections"
    }
}
