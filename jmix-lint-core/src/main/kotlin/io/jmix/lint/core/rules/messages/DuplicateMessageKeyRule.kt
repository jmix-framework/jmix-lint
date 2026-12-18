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

package io.jmix.lint.core.rules.messages

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.moduleMessages

class DuplicateMessageKeyRule : Rule {

    override val info = RuleInfo(
        id = "DuplicateMessageKeyInspection",
        name = "Duplicate message key in message bundles",
        description = "Reports a message key that is defined in more than one message bundle of the module for " +
            "the same locale. Only one of the values is used at runtime.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val bundles = context.moduleMessages().bundles
        return bundles.flatMap { bundle ->
            bundle.files.flatMap { (locale, file) ->
                val others = bundles.filter { it !== bundle }.mapNotNull { it.files[locale] }
                context.resources.properties(file).entries.flatMap { entry ->
                    others.filter { entry.key in context.resources.properties(it).keys }.map { other ->
                        finding(
                            "Message property '${entry.key}' conflicts with property with the same key in file '${other.fileName}'",
                            context.locate(file, entry.line, entry.column),
                            "${file.resourcePath}#${entry.key}",
                        )
                    }
                }
            }
        }
    }
}
