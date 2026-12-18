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
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.isEmbeddable
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.isJpaEntity

class DeclaringEnumClassRule : Rule {

    override val info = RuleInfo(
        id = "JmixDeclaringEnumClass",
        name = "EnumClass attribute declaration semantics",
        description = "Reports a persistent attribute declared with an EnumClass enum type. By Jmix convention, " +
            "the field has the enum's identifier type (e.g. String) and the getter and setter convert it.",
        defaultSeverity = Severity.WARNING,
    )

    /** The field and its accessors as Jmix Studio generates them for an enum attribute. */
    private fun hint(fieldName: String, enumClass: ClassInfo, idType: String?): String {
        val enumName = enumClass.simpleName
        val property = fieldName.replaceFirstChar(Char::uppercaseChar)
        val type = idType?.substringAfterLast('.') ?: "String"
        val fromId = enumClass.methods.any { it.name == "fromId" && it.isStatic }
        return "Declare the field as `$type $fieldName`, and convert it in the accessors: `$enumName get$property()` " +
            (if (fromId) "returns `$enumName.fromId($fieldName)`" else "converts the id to the constant") +
            ", `set$property($enumName $fieldName)` stores `$fieldName == null ? null : $fieldName.getId()`."
    }

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            .filter { (it.isJmixEntity && it.isJpaEntity) || it.isEmbeddable }
            .flatMap { it.fields }
            .filter { !it.isStatic && it.hasAnnotation(*Jpa.COLUMN) }
            .mapNotNull { field ->
                val enumClass = classes.find(field.typeName)
                    ?.takeIf { it.isEnum && classes.implements(it, Jmix.ENUM_CLASS) }
                    ?: return@mapNotNull null
                val idType = enumClass.interfaceTypeArguments(Jmix.ENUM_CLASS).firstOrNull()
                val message = "Persistent enum attributes inherited from EnumClass must be declared using identifier type" +
                    (idType?.let { " ($it)" } ?: "")
                finding(message, context.locate(field), field.displayName, hint = hint(field.name, enumClass, idType))
            }
    }
}
