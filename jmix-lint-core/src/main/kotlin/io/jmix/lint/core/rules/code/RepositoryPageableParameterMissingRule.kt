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

package io.jmix.lint.core.rules.code

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Spring

class RepositoryPageableParameterMissingRule : Rule {

    override val info = RuleInfo(
        id = "JmixRepositoryPageableParameterMissing",
        name = "Missing Pageable parameter in a query returning Page",
        description = "Reports Jmix data repository methods that return a Page without a Pageable parameter.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            .filter { it.isInterface && classes.implements(it, Jmix.JMIX_DATA_REPOSITORY) }
            .flatMap { it.methods }
            // A raw Page is left alone, as in Studio.
            .filter { it.returnTypeName == Spring.PAGE && it.isReturnTypeParameterized }
            .filter { Spring.PAGEABLE !in it.parameterTypeNames }
            .map { finding("Query returning Page must have a Pageable parameter.", context.locate(it), it.displayName) }
    }
}
