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
            .map { finding("Field '${it.name}' has no JPA annotation", context.locate(it), it.displayName) }

    private fun needsPersistenceAnnotation(field: FieldInfo): Boolean =
        !field.isStatic &&
            !field.isTransient &&
            // Compiler-generated fields, such as Kotlin's `name$delegate`, have no counterpart in the source.
            '$' !in field.name &&
            field.annotations.none { annotation ->
                Jpa.PACKAGES.any { annotation.typeName.startsWith(it) } || annotation.typeName == Jmix.JMIX_PROPERTY
            }
}
