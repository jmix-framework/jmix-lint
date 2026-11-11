package io.jmix.lint.core.rules.entity

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jpa

class FetchEntityAttributeRule : Rule {

    override val info = RuleInfo(
        id = "JmixFetchEntityAttribute",
        name = "Incorrect JPA fetch type of an entity attribute",
        description = "Reports fetch types Jmix doesn't support: EAGER on relations (Jmix loads references " +
            "according to fetch plans), an implicit EAGER on @OneToOne and @ManyToOne, and LAZY on @Basic " +
            "attributes.",
        defaultSeverity = Severity.WARNING,
    )

    private val toOne = arrayOf(*Jpa.ONE_TO_ONE, *Jpa.MANY_TO_ONE)
    private val relations = arrayOf(*Jpa.ONE_TO_ONE, *Jpa.MANY_TO_ONE, *Jpa.ONE_TO_MANY, *Jpa.MANY_TO_MANY)

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .flatMap { it.fields }
            .flatMap { field -> problems(field).map { finding(it, context.locate(field), field.displayName) } }

    private fun problems(field: FieldInfo): List<String> = buildList {
        if (field.annotation(*Jpa.BASIC)?.enumConstant(Jpa.FETCH) == Jpa.LAZY) {
            add("Jmix framework doesn't support LAZY fetch type for datatype fields")
        }
        val relation = field.annotation(*relations) ?: return@buildList
        if (!relation.isDeclared(Jpa.FETCH) && relation.typeName in toOne) {
            add(
                "Implicit fetch type. Default fetch type for this relationship is 'EAGER'. " +
                    "It is recommended to control entity graph fetching by using fetch plans"
            )
        } else if (relation.enumConstant(Jpa.FETCH) == Jpa.EAGER) {
            add("Jmix framework doesn't support EAGER fetch type for relations")
        }
    }
}
