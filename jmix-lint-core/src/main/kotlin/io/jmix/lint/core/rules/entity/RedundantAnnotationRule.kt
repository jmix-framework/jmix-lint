package io.jmix.lint.core.rules.entity

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.isDtoEntity
import io.jmix.lint.core.jmix.isMandatory

class RedundantAnnotationRule : Rule {

    override val info = RuleInfo(
        id = "JmixRedundantAnnotation",
        name = "Redundant @JmixProperty annotation",
        description = "Reports @JmixProperty on a field of a DTO entity that doesn't use " +
            "annotatedPropertiesOnly, when the field isn't mandatory. Every field of such an entity is a " +
            "property already; @JmixProperty only adds mandatory = true.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isDtoEntity && it.annotation(Jmix.JMIX_ENTITY)?.boolean("annotatedPropertiesOnly") != true }
            .flatMap { it.fields }
            .filter { !it.isStatic && '$' !in it.name && it.hasAnnotation(Jmix.JMIX_PROPERTY) && !it.isMandatory }
            .map { field -> finding(message(field), context.locate(field), field.displayName) }

    private fun message(field: FieldInfo): String = "Field '${field.name}' has redundant @JmixProperty annotation"
}
