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
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.isDtoEntity
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.isJpaEntity

class EntityFieldWithoutAnnotationRule : Rule {

    override val info = RuleInfo(
        id = "JmixEntityFieldWithoutAnnotation",
        name = "Entity field without JPA annotation",
        description = "Reports fields of JPA entities, embeddables and mapped superclasses that carry no JPA " +
            "annotation and no @JmixProperty. The JPA provider still persists such a field under a default " +
            "column name; mark it explicitly, or with @Transient if it must not be stored. Static and " +
            "transient fields aren't persisted and aren't reported.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity && !it.isDtoEntity }
            .flatMap { it.fields }
            .filter { needsPersistenceAnnotation(it) }
            .map { finding("Field '${it.name}' has no JPA annotation", context.locate(it), it.displayName, hint = hint(context, it)) }

    /** The annotations Jmix Studio gives such an attribute, with its column named as Studio names them. */
    private fun hint(context: LintContext, field: FieldInfo): String {
        val column = field.name.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").uppercase()
        val type = context.classes.find(field.typeName)
        val store = if (type != null && type.isJmixEntity && type.isJpaEntity) {
            "`@JoinColumn(name = \"${column}_ID\")` with `@ManyToOne(fetch = FetchType.LAZY)`"
        } else {
            "`@Column(name = \"$column\")`"
        }
        return "Add $store to store it, or JPA's `@Transient` if it must not be stored."
    }

    private fun needsPersistenceAnnotation(field: FieldInfo): Boolean =
        !field.isStatic &&
            !field.isTransient &&
            // Compiler-generated fields, such as Kotlin's `name$delegate`, have no counterpart in the source.
            '$' !in field.name &&
            field.annotations.none { annotation ->
                Jpa.PACKAGES.any { annotation.typeName.startsWith(it) } || annotation.typeName == Jmix.JMIX_PROPERTY
            }
}
