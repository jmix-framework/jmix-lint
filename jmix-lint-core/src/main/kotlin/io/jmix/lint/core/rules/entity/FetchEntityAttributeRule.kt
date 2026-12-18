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
import io.jmix.lint.core.Problem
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
            .flatMap { field ->
                problems(field).map { finding(it.message, context.locate(field), field.displayName, hint = it.hint) }
            }

    private fun problems(field: FieldInfo): List<Problem> = buildList {
        if (field.annotation(*Jpa.BASIC)?.enumConstant(Jpa.FETCH) == Jpa.LAZY) {
            add(Problem("Jmix framework doesn't support LAZY fetch type for datatype fields", "Remove `fetch = FetchType.LAZY`."))
        }
        val relation = field.annotation(*relations) ?: return@buildList
        val lazy = "Declare `@${relation.shortName}(fetch = FetchType.LAZY)` and load the reference with a fetch plan " +
            "that includes it."
        if (!relation.isDeclared(Jpa.FETCH) && relation.typeName in toOne) {
            add(
                Problem(
                    "Implicit fetch type. Default fetch type for this relationship is 'EAGER'. " +
                        "It is recommended to control entity graph fetching by using fetch plans",
                    lazy,
                )
            )
        } else if (relation.enumConstant(Jpa.FETCH) == Jpa.EAGER) {
            add(Problem("Jmix framework doesn't support EAGER fetch type for relations", lazy))
        }
    }
}
