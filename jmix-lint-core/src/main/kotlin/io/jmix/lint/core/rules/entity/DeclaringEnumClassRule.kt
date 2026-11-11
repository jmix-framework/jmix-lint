package io.jmix.lint.core.rules.entity

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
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
                finding(message, context.locate(field), field.displayName)
            }
    }
}
