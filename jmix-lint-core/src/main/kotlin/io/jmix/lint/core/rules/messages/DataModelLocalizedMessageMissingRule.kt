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

package io.jmix.lint.core.rules.messages

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.bytecode.MemberInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.Spring
import io.jmix.lint.core.jmix.isDtoEntity
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.isMappedSuperclass
import io.jmix.lint.core.jmix.moduleMessages

/**
 * Port of Studio's `DataModelLocalizedMessageMissingInspection`: an entity or enum class, an attribute of an
 * entity or a constant of an enum without a localized message. The message key is
 * `<package>/<Class>` or `<package>/<Class>.<attribute>`; it counts as present if a file of any locale of the
 * module's message bundles has it. A mapped superclass has messages for its attributes only. Studio's
 * class-level `DataModelAttributesLocalizationMissingInspection` reports the same messages again for its
 * quick fix and isn't ported.
 */
class DataModelLocalizedMessageMissingRule : Rule {

    override val info = RuleInfo(
        id = "JmixDataModelLocalizedMessageMissing",
        name = "Localized message not found",
        description = "Reports an entity or enum class, an entity attribute or an enum constant without a " +
            "localized message in the module's message bundles.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        // Without an application or Jmix module class, the module has no main message bundle to look in
        val configured = context.classes.projectClasses.any { it.hasAnnotation(Spring.SPRING_BOOT_APPLICATION, Jmix.JMIX_MODULE) }
        if (!configured) return emptyList()
        val bundles = context.moduleMessages().bundles
        val keys = bundles
            .flatMap { it.files.values }
            .flatMap { context.resources.properties(it).keys }
            .toSet()
        // The main bundle comes first; Studio adds the messages of the data model there
        val files = bundles.firstOrNull()?.files.orEmpty().entries.sortedBy { it.key }
            .map { "`${context.relativePath(it.value.path)}`" }
        return context.classes.projectClasses
            // Studio checks the top-level classes of each file
            .filter { '$' !in it.name && (it.isJmixEntity || (it.isEnum && context.classes.implements(it, Jmix.ENUM_CLASS))) }
            .flatMap { check(context, it, keys, files) }
    }

    /** Where the key goes: each file of the module's main message bundle. */
    private fun hint(key: String, files: List<String>): String =
        if (files.isEmpty()) "Add the key `$key` to the module's main message bundle (`messages.properties`)."
        else "Add the key `$key` to ${files.joinToString(", ")}."

    private fun check(context: LintContext, classInfo: ClassInfo, keys: Set<String>, files: List<String>): List<Finding> {
        val kind = if (classInfo.isEnum) "enum" else "entity"
        val prefix = classInfo.packageName.let { if (it.isEmpty()) "" else "$it/" } + classInfo.simpleName
        val findings = mutableListOf<Finding>()
        if (!classInfo.isMappedSuperclass && prefix !in keys) {
            findings += finding(
                "Localized message not found for $kind class \"${classInfo.simpleName}\"",
                context.locate(classInfo),
                classInfo.displayName,
                hint = hint(prefix, files),
            )
        }
        for ((name, member) in attributes(context, classInfo)) {
            if ("$prefix.$name" in keys) continue
            findings += finding(
                "Localized message not found for $kind attribute \"$name\"",
                context.locate(member),
                "${classInfo.displayName}.$name",
                hint = hint("$prefix.$name", files),
            )
        }
        return findings
    }

    /**
     * The constants of an enum; for an entity, the fields Studio counts as attributes
     * (`EntityUtil.isActualEntityField`: neither static nor final, and persistent, a DTO attribute or
     * annotated @JmixProperty), then the public getters annotated @JmixProperty of other properties. Only
     * members written in the source.
     */
    private fun attributes(context: LintContext, classInfo: ClassInfo): List<Pair<String, MemberInfo>> {
        if (classInfo.isEnum) {
            return classInfo.fields.filter { it.isEnumConstant && context.sources.declares(it) }.map { it.name to it }
        }
        val fields = classInfo.fields
            .filter { !it.isStatic && !it.isFinal && context.sources.declares(it) && isAttributeField(classInfo, it) }
            .map { it.name to it }
        val fieldNames = fields.map { it.first }.toSet()
        val getters = classInfo.methods
            .filter { it.isPublic && !it.isStatic && it.hasAnnotation(Jmix.JMIX_PROPERTY) && context.sources.declaration(it) != null }
            .mapNotNull { method -> getterProperty(method)?.let { it to method } }
            .filter { it.first !in fieldNames }
            .distinctBy { it.first }
        return fields + getters
    }

    private fun isAttributeField(classInfo: ClassInfo, field: FieldInfo): Boolean {
        val dto = classInfo.isDtoEntity
        val annotatedOnly = classInfo.annotation(Jmix.JMIX_ENTITY)?.boolean("annotatedPropertiesOnly") == true
        return (dto && !annotatedOnly) || field.hasAnnotation(Jmix.JMIX_PROPERTY) || (!dto && !field.hasAnnotation(*Jpa.TRANSIENT))
    }

    /** `getName()` and `isActive()` (boolean) → `name`, `active`, as `java.beans.Introspector`; null for other methods. */
    private fun getterProperty(method: MethodInfo): String? {
        if (method.parameterTypeNames.isNotEmpty() || method.returnTypeName == "void") return null
        val base = when {
            method.name.startsWith("get") && method.name.length > 3 -> method.name.substring(3)
            method.name.startsWith("is") && method.name.length > 2 && method.returnTypeName == "boolean" -> method.name.substring(2)
            else -> return null
        }
        if (!base[0].isUpperCase()) return null
        return if (base.length > 1 && base[1].isUpperCase()) base else base.replaceFirstChar { it.lowercaseChar() }
    }
}
