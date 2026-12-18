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

package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.Hints
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ObjectCreation
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Vaadin

class IncorrectCreateUiComponentRule : Rule {

    override val info = RuleInfo(
        id = "JmixIncorrectCreateGuiComponent",
        name = "Manually created UI component",
        description = "Reports Jmix UI components created by calling their constructor. Components should be " +
            "created with UiComponents#create(), so that Jmix applies the registered implementation and its defaults.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses.asSequence()
            .flatMap { it.instructions }
            .filterIsInstance<ObjectCreation>()
            .filter { it.className.startsWith("io.jmix.") }
            .filter { creation -> classes.find(creation.className)?.let { classes.extends(it, Vaadin.COMPONENT) } == true }
            .map { creation ->
                finding(
                    MESSAGE,
                    context.locate(creation),
                    creation.displayName,
                    hint = "Inject `io.jmix.flowui.UiComponents` and call " +
                        "`create(${Hints.className(creation.className)}.class)` (`::class.java` in Kotlin).",
                )
            }
            .toList()
    }

    private companion object {
        const val MESSAGE = "UI component is created by calling constructor. The recommended way is to use UiComponents#create()"
    }
}
