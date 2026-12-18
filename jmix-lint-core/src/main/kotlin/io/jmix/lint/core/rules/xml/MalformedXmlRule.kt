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

package io.jmix.lint.core.rules.xml

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.rules.fetchplan.FetchPlanConfigs
import io.jmix.lint.core.rules.menu.MenuConfigs

/**
 * Not a Studio inspection: in the IDE, the XML editor reports these errors. Here, the other rules skip a
 * file they can't parse, so without this rule nothing would say that the file wasn't checked.
 */
class MalformedXmlRule : Rule {

    override val info = RuleInfo(
        id = "JmixLintMalformedXml",
        name = "Malformed XML configuration file",
        description = "Reports menu and fetch plan configuration files that aren't well-formed XML. Jmix can't " +
            "load such a file, and the other rules can't check it.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> =
        CHECKED_ROOT_ELEMENTS.flatMap { context.resources.xmlErrors(it) }.map { error ->
            finding(
                "File is not well-formed XML: ${error.message}",
                context.locate(error.file, error.line, error.column),
                error.file.resourcePath,
            )
        }

    private companion object {
        /** The files other rules read. */
        val CHECKED_ROOT_ELEMENTS = listOf(MenuConfigs.ROOT, FetchPlanConfigs.ROOT)
    }
}
