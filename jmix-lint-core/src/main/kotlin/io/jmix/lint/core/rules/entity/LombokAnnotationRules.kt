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
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Lombok
import io.jmix.lint.core.jmix.isEmbeddable
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.source.SourceLanguage

/**
 * Reports a Lombok annotation that generates `equals()` and `hashCode()` from the fields of an entity.
 * Lombok annotations exist in the source only, so they are read from the entity's Java source file.
 */
abstract class LombokEntityAnnotationRule(private val annotationName: String, private val message: String) : Rule {

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity && !it.isEmbeddable }
            .mapNotNull { entity ->
                val file = context.sources.sourceFile(entity) ?: return@mapNotNull null
                val outline = context.sources.outline(file)?.takeIf { it.language == SourceLanguage.JAVA } ?: return@mapNotNull null
                val declaration = context.sources.declaration(entity) ?: return@mapNotNull null
                val annotation = declaration.annotations.firstOrNull { outline.refersTo(it, annotationName) } ?: return@mapNotNull null
                finding(message, context.locate(entity, annotation.line, annotation.column), entity.displayName, hint = HINT)
            }
}

private const val HINT = "Use @Getter and @Setter instead. Jmix's entity enhancing adds equals() and hashCode() that " +
    "compare instances by their id."

class LombokDataRule : LombokEntityAnnotationRule(
    Lombok.DATA,
    "Do not use @Data for Jmix entities. It will break comparison of entity instances.",
) {
    override val info = RuleInfo(
        id = "LombokDataInspection",
        name = "Lombok @Data on a Jmix entity",
        description = "Reports Lombok's @Data on a Jmix entity (not an embeddable) in Java. It generates " +
            "equals() and hashCode() from all fields, which breaks comparison of entity instances.",
        defaultSeverity = Severity.WARNING,
    )
}

class LombokEqualsAndHashCodeRule : LombokEntityAnnotationRule(
    Lombok.EQUALS_AND_HASH_CODE,
    "Do not use @EqualsAndHashCode for Jmix entities. It will break comparison of entity instances.",
) {
    override val info = RuleInfo(
        id = "LombokEqualsAndHashCodeInspection",
        name = "Lombok @EqualsAndHashCode on a Jmix entity",
        description = "Reports Lombok's @EqualsAndHashCode on a Jmix entity (not an embeddable) in Java. It " +
            "generates equals() and hashCode() from fields, which breaks comparison of entity instances.",
        defaultSeverity = Severity.WARNING,
    )
}
