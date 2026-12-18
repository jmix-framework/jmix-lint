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

package io.jmix.lint.core.rules.security

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.Instruction
import io.jmix.lint.core.bytecode.MethodCall
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.bytecode.bodyInstructions
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Security
import io.jmix.lint.core.jmix.isDataLoadCall

/**
 * Port of Studio's `DataLoadInRowLevelPredicateInspection`: a data load (see [isDataLoadCall]) in a
 * `@PredicateRowLevelPolicy` method of a `@RowLevelRole` interface, the lambdas and anonymous classes written in
 * it included. The predicate runs for every row checked.
 */
class DataLoadInRowLevelPredicateRule : Rule {

    override val info = RuleInfo(
        id = "JmixDataLoadInRowLevelPredicate",
        name = "Data load in row-level predicate policy",
        description = "Reports DataManager loads and JmixDataRepository reads inside @PredicateRowLevelPolicy " +
            "methods of row-level roles: the predicate runs for every row.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            .filter { it.isInterface && it.hasAnnotation(Security.ROW_LEVEL_ROLE) }
            .flatMap { role ->
                role.methods.filter { it.hasAnnotation(Security.PREDICATE_ROW_LEVEL_POLICY) }.flatMap { body(context, role, it) }
            }
            .filterIsInstance<MethodCall>()
            .filter { classes.isDataLoadCall(it) }
            .map { call -> finding(MESSAGE, context.locate(call), "${call.displayName}@${call.line}") }
            .distinctBy { it.location to it.target }
    }

    /**
     * The policy method's body. A Kotlin interface compiled without JVM default methods keeps it in a static
     * method of `<Role>$DefaultImpls` that takes the role as its first parameter.
     */
    private fun body(context: LintContext, role: ClassInfo, method: MethodInfo): List<Instruction> {
        val classes = context.classes
        if (!method.isAbstract) return classes.bodyInstructions(role, method.name, method.descriptor)
        val defaultImpls = classes.find(role.name + DEFAULT_IMPLS) ?: return emptyList()
        val descriptor = "(L" + role.name.replace('.', '/') + ";" + method.descriptor.removePrefix("(")
        return classes.bodyInstructions(defaultImpls, method.name, descriptor)
    }

    private companion object {
        const val DEFAULT_IMPLS = "\$DefaultImpls"
        const val MESSAGE = "Data is loaded inside a row-level predicate policy. The predicate runs for every row, " +
            "which may cause N+1 queries; consider a @JpqlRowLevelPolicy instead"
    }
}
