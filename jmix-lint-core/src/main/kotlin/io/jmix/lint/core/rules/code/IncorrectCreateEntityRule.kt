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
import io.jmix.lint.core.Hints
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ObjectCreation
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.isJmixEntity

class IncorrectCreateEntityRule : Rule {

    override val info = RuleInfo(
        id = "JmixIncorrectCreateEntity",
        name = "Persistent entity creation",
        description = "Reports entities created by calling their constructor. Entities should be created with " +
            "DataManager#create() or Metadata#create(), which initialize them for Jmix.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses.asSequence()
            .flatMap { it.instructions }
            .filterIsInstance<ObjectCreation>()
            // A `new` without a line is compiler-generated, such as the one in a Kotlin data class's copy().
            .filter { it.line != null }
            .filter { it.className != Jmix.KEY_VALUE_ENTITY }
            .mapNotNull { creation ->
                val entity = classes.find(creation.className)?.takeIf { it.isJmixEntity } ?: return@mapNotNull null
                finding(
                    "Entity is created by calling constructor. It is recommended to use DataManager#create(${entity.simpleName}.class)",
                    context.locate(creation),
                    creation.displayName,
                    hint = "Inject `io.jmix.core.DataManager` and call `create(${Hints.className(entity.name)}.class)` " +
                        "(`::class.java` in Kotlin), or `io.jmix.core.Metadata#create` where no DataManager is at hand.",
                )
            }
            .toList()
    }
}
