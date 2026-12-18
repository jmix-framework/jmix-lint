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
import io.jmix.lint.core.bytecode.MethodCall
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix

class UnusedSaveResultRule : Rule {

    override val info = RuleInfo(
        id = "JmixUnusedSaveResult",
        name = "Unused DataManager.save() result",
        description = "Reports calls to DataManager.save() whose result is discarded. save() reloads the saved " +
            "entity and returns it; when the result isn't used, saveWithoutReload() avoids the reload. Not " +
            "reported for Jmix versions before 2.6, which don't have that method.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses.asSequence()
            .flatMap { it.instructions }
            .filterIsInstance<MethodCall>()
            .filter { it.name == "save" && it.isResultDiscarded }
            .filter { it.parameterTypeNames != listOf(Jmix.SAVE_CONTEXT) }
            .filter { isDataManager(classes, it.ownerName) }
            // Jmix has saveWithoutReload() since 2.6. Before that there is nothing to suggest.
            .filter { hasSaveWithoutReload(classes, it.ownerName) }
            .map { finding(MESSAGE, context.locate(it), it.displayName) }
            .toList()
    }

    private fun isDataManager(classes: ProjectClasses, ownerName: String): Boolean {
        if (ownerName in DATA_MANAGERS) return true
        val owner = classes.find(ownerName) ?: return false
        return DATA_MANAGERS.any { classes.isSubtype(owner, it) }
    }

    private fun hasSaveWithoutReload(classes: ProjectClasses, ownerName: String): Boolean =
        classes.find(ownerName)?.let { classes.hasMethod(it, SAVE_WITHOUT_RELOAD) } == true

    private companion object {
        const val SAVE_WITHOUT_RELOAD = "saveWithoutReload"
        val DATA_MANAGERS = setOf(Jmix.DATA_MANAGER, Jmix.UNCONSTRAINED_DATA_MANAGER)
        const val MESSAGE = "Result of DataManager.save() is not used; use saveWithoutReload() to avoid a redundant reload"
    }
}
