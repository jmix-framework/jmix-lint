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
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.isJpaEntity

class ManualEqualsHashCodeRule : Rule {

    override val info = RuleInfo(
        id = "JmixManualEqualsHashcodeListener",
        name = "Manually implemented equals() and hashCode() in an entity",
        description = "Reports equals() and hashCode() declared in a JPA entity. Jmix entities are compared by " +
            "identifier, and entity enhancing adds these methods; a hand-written version breaks entity " +
            "equality across transactions and in collections.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJpaEntity }
            .flatMap { it.methods }
            .filter { it.name == "equals" || it.name == "hashCode" }
            // Only those written in the source count, as in Studio: the enhancer may have added them, and
            // Kotlin generates them for a data class.
            .filter { context.sources.declares(it) }
            .map { finding(MESSAGE, context.locate(it), it.displayName) }

    private companion object {
        const val MESSAGE = "Methods equals() and hashCode() are added automatically in gradle plugin during " +
            "entity enhancing. Severe issues may occur in case of manual creation of these methods and mixing " +
            "them with business logic or another inaccurate definition."
    }
}
