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
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.isMappedSuperclass

class MappedSuperclassWithoutInheritorsRule : Rule {

    override val info = RuleInfo(
        id = "JmixMappedSuperclassEntityWithoutInheritors",
        name = "MappedSuperclass entity without inheritors",
        description = "Reports a @MappedSuperclass entity that no entity in the same module extends. Entity " +
            "enhancing handles it incorrectly in that case.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        val entities = classes.projectClasses.filter { it.isJmixEntity }
        val extended = entities.flatMap { entity -> classes.superclasses(entity).map { it.name } }.toSet()
        return entities
            .filter { it.isMappedSuperclass && it.name !in extended }
            .map {
                finding(
                    "@MappedSuperclass entity will be enhanced incorrectly if there is no inheritors in the same module",
                    context.locate(it),
                    it.displayName,
                )
            }
    }
}
