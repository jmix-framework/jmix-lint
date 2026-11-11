package io.jmix.lint.core.rules.entity

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.allMembers
import io.jmix.lint.core.jmix.isEmbeddable
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.isMappedSuperclass

class EntityIdMissingRule : Rule {

    override val info = RuleInfo(
        id = "JmixEntityIdMissing",
        name = "Entity has no id attribute",
        description = "Reports an entity without a primary key attribute (@Id, @EmbeddedId or @JmixId), " +
            "neither declared nor inherited. Mapped superclasses and embeddables are not checked.",
        defaultSeverity = Severity.WARNING,
    )

    private val idAnnotations = arrayOf(*Jpa.ID, *Jpa.EMBEDDED_ID, Jmix.JMIX_ID)

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity && !it.isMappedSuperclass && !it.isEmbeddable }
            .filter { entity -> context.classes.allMembers(entity).none { it.hasAnnotation(*idAnnotations) } }
            .map { finding("Entity has no id attribute", context.locate(it), it.displayName) }
}
