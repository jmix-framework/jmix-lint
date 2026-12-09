package io.jmix.lint.core.rules.entity

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.allMembers
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.members

class DuplicatedVersionAnnotationRule : Rule {

    override val info = RuleInfo(
        id = "JmixDuplicatedVersionAnnotation",
        name = "Duplicated @Version annotation",
        description = "Reports an entity with more than one @Version attribute, declared in the class " +
            "or inherited.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity }
            .flatMap { entity ->
                val own = entity.members.filter { it.hasAnnotation(*Jpa.VERSION) }
                val all = context.classes.allMembers(entity).filter { it.hasAnnotation(*Jpa.VERSION) }
                when {
                    own.size > 1 -> own.drop(1).map { it to own.first() }
                    all.size > 1 && own.isNotEmpty() -> listOf(own.first() to all.first { it !in own })
                    else -> emptyList()
                }
            }
            .map { (member, other) ->
                finding(
                    "Entity can have only one @Version annotation",
                    context.locate(member),
                    member.displayName,
                    hint = "`${other.displayName}` has @Version too: keep one of them.",
                )
            }
}
