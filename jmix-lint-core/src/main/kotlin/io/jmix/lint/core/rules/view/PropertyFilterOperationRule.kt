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

package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.Hints
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.COLLECTION_TYPES
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.propertyReferenceClass
import io.jmix.lint.core.jmix.propertyType
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement

/**
 * Port of Studio's `PropertyFilterOperationInspection` for Flow UI: a `propertyFilter` whose operation doesn't
 * fit the type of its property, the property resolved through the entity of the data container whose loader
 * the filter (or its generic filter) names. The operations are those of Jmix's
 * `PropertyFilterSupport.getAvailableOperations`, as Studio's check uses them on its `feature/jmix-lint`
 * branch: a primitive counts as its wrapper, a to-many reference has only the collection operations, and a
 * type Jmix has no list for gets `EQUAL`, `NOT_EQUAL` and `IS_SET`. Element collections aren't checked.
 *
 * The operations depend on the Jmix version, which the project's `jmix-flowui` tells: only the constants of its
 * `PropertyFilter.Operation` count (`IN_LIST`, `NOT_IN_LIST` and `IN_INTERVAL` exist since Jmix 2.3, `DATE_EQUALS`
 * since 2.7.0), and a `FileRef` property has only `IS_SET` since 2.7.5. Without `jmix-flowui` on the classpath the
 * rule assumes the latest version.
 *
 * An operation that isn't a constant of the enum is an error: Jmix loads it with `Enum.valueOf`, so the view fails
 * to open. Since Jmix 3.0 `PropertyFilter.setOperation` rejects an operation the property doesn't have once the
 * filter has its data loader, which a filter of a `genericFilter` gets before its operation: an error there too.
 * A standalone filter gets its data loader after its operation, and Jmix 2.x doesn't check: a warning.
 */
class PropertyFilterOperationRule : Rule {

    override val info = RuleInfo(
        id = "JmixPropertyFilterOperation",
        name = "Non-appropriate operation type for the property",
        description = "Reports propertyFilter components in Flow UI descriptors whose operation doesn't fit the " +
            "type of the property.",
        defaultSeverity = Severity.ERROR,
    )


    override fun check(context: LintContext): List<Finding> {
        val version = JmixVersion.of(context)
        val inheritance = DescriptorInheritance(context)
        return ViewDescriptors.of(context).flatMap { document ->
            val scope = inheritance.scope(document)
            scope.all()
                .filter { it.name == PROPERTY_FILTER && DescriptorElements.isFlowElement(it) }
                .mapNotNull { check(context, version, document, scope, it) }
                .toList()
        }
    }

    /** What the project's Jmix version offers. */
    private class JmixVersion(val operations: Set<String>, val checksOperation: Boolean, val fileRefIsSetOnly: Boolean) {
        companion object {
            fun of(context: LintContext): JmixVersion {
                val operations = context.classes.find(OPERATION_ENUM)?.fields
                    ?.filter { it.isEnumConstant }?.map { it.name }?.toSet()?.takeIf { it.isNotEmpty() }
                val filter = context.classes.find(PROPERTY_FILTER_CLASS)
                val support = context.classes.find(PROPERTY_FILTER_SUPPORT)
                return JmixVersion(
                    operations = operations ?: ALL_OPERATIONS,
                    checksOperation = filter?.stringConstants?.any { it.startsWith(OPERATION_CHECK_MESSAGE) } ?: true,
                    fileRefIsSetOnly = support?.referencedClassNames?.contains(FILE_REF) ?: true,
                )
            }
        }
    }

    private fun check(
        context: LintContext,
        version: JmixVersion,
        document: XmlDocument,
        scope: DescriptorScope,
        filter: XmlElement,
    ): Finding? {
        val operation = filter.attribute(OPERATION)?.takeIf { it.isNotBlank() } ?: return null
        val property = filter.attribute(PROPERTY)?.takeIf { it.isNotBlank() } ?: return null
        val own = scope.own(filter, OPERATION) ?: return null
        val genericFilter = DescriptorElements.ancestors(filter).firstOrNull { it.name == GENERIC_FILTER }
        val entity = entity(context, scope, genericFilter ?: filter) ?: return null
        val operations = operations(context, version, entity, property)?.intersect(version.operations) ?: return null
        if (operation in operations) return null
        val constant = operation in version.operations
        val severity = if (!constant || version.checksOperation && genericFilter != null) Severity.ERROR else Severity.WARNING
        val alternatives = Hints.alternatives(operation, operations, "operations for `$property`") ?: "No operation fits `$property`."
        return finding(
            "Non-appropriate operation type \"$operation\" for the property \"$property\"",
            context.locate(document.file, own, OPERATION),
            "${document.file.resourcePath}#$property@${own.line}",
            severity,
            hint = if (constant) alternatives else "This Jmix has no operation `$operation`. $alternatives",
        )
    }

    /**
     * The entity of the container whose loader the filter, or the generic filter around it, names, in the descriptor
     * merged into those it extends.
     */
    private fun entity(context: LintContext, scope: DescriptorScope, owner: XmlElement): ClassInfo? {
        val loaderId = owner.attribute(DATA_LOADER) ?: return null
        val loader = scope.all().firstOrNull { it.name == LOADER && it.attribute(DescriptorElements.ID) == loaderId }
        val className = loader?.parent?.attribute(CLASS) ?: return null
        return context.classes.find(className)?.takeIf { it.isJmixEntity }
    }

    /** The operations Jmix offers for the property path; null if it can't be resolved or isn't checked. */
    private fun operations(context: LintContext, version: JmixVersion, entity: ClassInfo, path: String): Set<String>? {
        val classes = context.classes
        val names = path.split('.')
        var owner = entity
        for (name in names.dropLast(1)) {
            owner = classes.propertyReferenceClass(owner, name) ?: return null
        }
        val type = classes.propertyType(owner, names.last()) ?: return null
        val collection = type.name in COLLECTION_TYPES
        val elementName = (if (collection) type.arguments.singleOrNull() else type.name) ?: return null
        val element = classes.find(elementName)
        return when {
            element != null && element.isJmixEntity -> if (collection) COLLECTION_OPERATIONS else REFERENCE_OPERATIONS
            collection -> null
            element != null && element.isEnum -> REFERENCE_OPERATIONS
            else -> datatypeOperations(context, version, BOXED[elementName] ?: elementName)
        }
    }

    private fun datatypeOperations(context: LintContext, version: JmixVersion, typeName: String): Set<String> = when (typeName) {
        STRING -> STRING_OPERATIONS
        in DATE_TIME_TYPES -> DATE_TIME_OPERATIONS
        in TIME_TYPES -> TIME_OPERATIONS
        BOOLEAN -> DEFAULT_OPERATIONS
        UUID, URI -> UUID_OPERATIONS
        FILE_REF -> if (version.fileRefIsSetOnly) setOf(IS_SET) else DEFAULT_OPERATIONS
        else -> {
            val number = context.classes.find(typeName)?.let { context.classes.extends(it, NUMBER) } == true
            if (number) NUMBER_OPERATIONS else DEFAULT_OPERATIONS
        }
    }

    private companion object {
        const val PROPERTY_FILTER = "propertyFilter"
        const val GENERIC_FILTER = "genericFilter"
        const val LOADER = "loader"
        const val OPERATION = "operation"
        const val PROPERTY = "property"
        const val DATA_LOADER = "dataLoader"
        const val CLASS = "class"

        const val PROPERTY_FILTER_CLASS = "io.jmix.flowui.component.propertyfilter.PropertyFilter"
        const val OPERATION_ENUM = "$PROPERTY_FILTER_CLASS\$Operation"
        /** The message of the check of `PropertyFilter.setOperation`, since Jmix 3.0. */
        const val OPERATION_CHECK_MESSAGE = "Operation '%s' is not available for property '%s'"
        const val PROPERTY_FILTER_SUPPORT = "io.jmix.flowui.component.propertyfilter.PropertyFilterSupport"
        const val FILE_REF = Jmix.FILE_REF
        const val IS_SET = "IS_SET"

        const val STRING = "java.lang.String"
        const val BOOLEAN = "java.lang.Boolean"
        const val NUMBER = "java.lang.Number"
        const val UUID = "java.util.UUID"
        const val URI = "java.net.URI"

        val DATE_TIME_TYPES = setOf("java.util.Date", "java.sql.Date", "java.time.LocalDate", "java.time.LocalDateTime", "java.time.OffsetDateTime")
        val TIME_TYPES = setOf("java.sql.Time", "java.time.LocalTime", "java.time.OffsetTime")
        val BOXED = mapOf(
            "boolean" to BOOLEAN, "byte" to "java.lang.Byte", "char" to "java.lang.Character", "short" to "java.lang.Short",
            "int" to "java.lang.Integer", "long" to "java.lang.Long", "float" to "java.lang.Float", "double" to "java.lang.Double",
        )

        val DEFAULT_OPERATIONS = setOf("EQUAL", "NOT_EQUAL", IS_SET)
        val REFERENCE_OPERATIONS = DEFAULT_OPERATIONS + setOf("IN_LIST", "NOT_IN_LIST")
        val COLLECTION_OPERATIONS = setOf("IS_COLLECTION_EMPTY", "MEMBER_OF_COLLECTION", "NOT_MEMBER_OF_COLLECTION")
        val UUID_OPERATIONS = REFERENCE_OPERATIONS
        val STRING_OPERATIONS = REFERENCE_OPERATIONS + setOf("CONTAINS", "NOT_CONTAINS", "STARTS_WITH", "ENDS_WITH")
        val COMPARISONS = DEFAULT_OPERATIONS + setOf("GREATER", "GREATER_OR_EQUAL", "LESS", "LESS_OR_EQUAL")
        val NUMBER_OPERATIONS = COMPARISONS + setOf("IN_LIST", "NOT_IN_LIST")
        val DATE_TIME_OPERATIONS = NUMBER_OPERATIONS + setOf("IN_INTERVAL", "DATE_EQUALS")
        val TIME_OPERATIONS = COMPARISONS + "IN_INTERVAL"
        val ALL_OPERATIONS = STRING_OPERATIONS + DATE_TIME_OPERATIONS + COLLECTION_OPERATIONS
    }
}
