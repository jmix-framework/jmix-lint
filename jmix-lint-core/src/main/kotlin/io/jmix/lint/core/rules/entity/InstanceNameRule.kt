package io.jmix.lint.core.rules.entity

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.isJpaEntity
import io.jmix.lint.core.jmix.isMappedSuperclass
import io.jmix.lint.core.jmix.members

class InstanceNameRule : Rule {

    override val info = RuleInfo(
        id = "JmixInstanceName",
        name = "Instance name",
        description = "Reports an entity that declares no instance name: no @InstanceName of its own, " +
            "inherited, or on the entity it replaces. Without it, Jmix shows the entity id in lookups, " +
            "links and lists.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            .filter { it.isJmixEntity }
            .filter { entity ->
                val replaced = entity.annotation(Jmix.REPLACE_ENTITY)?.className("value")
                    ?.let(classes::find)
                    ?.takeIf { it.isJmixEntity }
                    ?: entity
                val needsInstanceName = replaced.isJpaEntity || (replaced.isJmixEntity && !replaced.isMappedSuperclass)
                needsInstanceName && !hasInstanceName(classes, entity) && !hasInstanceName(classes, replaced)
            }
            .map { finding("Missing InstanceName annotation", context.locate(it), it.displayName) }
    }

    private fun hasInstanceName(classes: ProjectClasses, entity: ClassInfo): Boolean =
        (listOf(entity) + classes.superclasses(entity)).any { type -> type.members.any { it.hasAnnotation(Jmix.INSTANCE_NAME) } }
}
