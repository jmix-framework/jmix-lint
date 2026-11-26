package io.jmix.lint.core.rules.entity

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.ReservedWords

class ReservedEntityAnnotationNameRule : Rule {

    override val info = RuleInfo(
        id = "JmixReservedEntityAnnotationName",
        name = "Reserved word used as entity or table name",
        description = "Reports an SQL reserved word as a @Table name and a JPQL reserved word as an @Entity " +
            "name. The SQL words are those of all databases Studio knows, so the name is safe on any of them.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses.flatMap { entity ->
            listOfNotNull(
                problem(context, entity, Jpa.TABLE, ReservedWords.SQL) {
                    "SQL reserved word \"$it\" cannot be used as a table name"
                },
                problem(context, entity, Jpa.ENTITY, ReservedWords.JPQL) {
                    "JPQL reserved word \"$it\" cannot be used as an entity name"
                },
            )
        }

    private fun problem(
        context: LintContext,
        entity: ClassInfo,
        annotationNames: Array<String>,
        reserved: Set<String>,
        message: (String) -> String,
    ): Finding? {
        val name = entity.annotation(*annotationNames)?.string("name") ?: return null
        if (name.uppercase() !in reserved) return null
        return finding(message(name), context.locateString(entity, name), entity.displayName)
    }
}
