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

package io.jmix.lint.gradle

import io.jmix.lint.core.BuiltInRules
import io.jmix.lint.core.Hints
import io.jmix.lint.core.JmixLint
import io.jmix.lint.core.RuleInfo
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.api.tasks.options.Option

/**
 * Lists the rules with their severity and name, or describes one with `--rule <id>`, so that the plugin explains
 * itself to someone who has only the build: a failure of [JmixLintTask] or [JmixLintAllTask] points here. Printed
 * at the quiet level, so that `-q` keeps it.
 */
@UntrackedTask(because = "Prints the rules every time it is asked to")
abstract class JmixLintRulesTask : DefaultTask() {

    @get:Option(option = "rule", description = "Describes the rule with this id instead of listing all of them.")
    @get:Input
    @get:Optional
    abstract val rule: Property<String>

    /** The rules that `disabledRules` of this project turns off, which are marked. */
    @get:Input
    abstract val disabledRules: SetProperty<String>

    /** This task's path, for the line that says how to describe a rule. */
    @get:Internal
    abstract val taskPath: Property<String>

    @TaskAction
    fun print() {
        val rules = BuiltInRules.all.map { it.info }.sortedBy { it.id }
        val id = rule.orNull?.trim()
        if (id == null) list(rules) else describe(rules, id)
    }

    private fun list(rules: List<RuleInfo>) {
        val disabled = disabledRules.get()
        val width = rules.maxOf { it.id.length }
        logger.quiet("Jmix Lint ${JmixLint.version}: ${rules.size} rules, each with the severity of its most severe findings.")
        logger.quiet(SEVERITIES)
        logger.quiet("")
        for (info in rules) {
            val mark = if (info.id in disabled) "  (disabled in this project)" else ""
            logger.quiet("${info.defaultSeverity.name.padEnd(SEVERITY_WIDTH)}${info.id.padEnd(width)}  ${info.name}$mark")
        }
        logger.quiet("")
        logger.quiet("To describe a rule: ./gradlew ${taskPath.get()} --rule <id>")
    }

    private fun describe(rules: List<RuleInfo>, id: String) {
        val info = rules.firstOrNull { it.id == id } ?: throw GradleException(
            listOfNotNull("Unknown Jmix Lint rule '$id'.", Hints.alternatives(id, rules.map { it.id }, "rule ids"))
                .joinToString(" ")
        )
        logger.quiet("${info.id}: ${info.name}")
        logger.quiet(info.description)
        logger.quiet("")
        logger.quiet(
            "Severity: ${info.defaultSeverity} at most. Each finding has its own severity, which the console and " +
                "the reports show."
        )
        logger.quiet(SEVERITIES)
        if (info.id in disabledRules.get()) {
            logger.quiet("Disabled in this project by disabledRules in jmixLint { }.")
        }
    }

    private companion object {
        const val SEVERITY_WIDTH = 9

        const val SEVERITIES = "ERROR: Jmix or the database throws when the application runs. " +
            "WARNING: the application works, but wrongly. INFO: no effect at runtime."
    }
}
