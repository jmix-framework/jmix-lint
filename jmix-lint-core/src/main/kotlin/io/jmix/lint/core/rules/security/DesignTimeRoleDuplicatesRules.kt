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
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Security
import io.jmix.lint.core.jmix.isResourceRole
import io.jmix.lint.core.jmix.scopeClasses

/**
 * Ports of Studio's `DesignTimeRoleDuplicatedCodeInspection` and `DesignTimeRoleDuplicatedNameInspection`: a
 * resource role whose `code` or `name` another resource role of the module or of its compile classpath (the
 * modules it depends on, add-ons) also has, as Studio searches the module's resolve scope. The finding names the
 * first such role: the module's own first, then the classpath's.
 */
abstract class DesignTimeRoleDuplicatedAttributeRule(private val attribute: String, private val label: String) : Rule {

    override fun check(context: LintContext): List<Finding> {
        val roles = context.scopeClasses(Security.RESOURCE_ROLE).filter { it.info.isResourceRole }
        return roles.filter { it.isOwn }.mapNotNull { role ->
            val value = role.info.annotation(Security.RESOURCE_ROLE)?.string(attribute) ?: return@mapNotNull null
            val other = roles.firstOrNull { it.info.name != role.info.name && it.info.annotation(Security.RESOURCE_ROLE)?.string(attribute) == value }
                ?: return@mapNotNull null
            finding(
                "$label $value is already used by ${other.info.displayName}",
                context.locateAnnotation(role.info, Security.RESOURCE_ROLE),
                "${role.info.displayName}@$attribute",
            )
        }
    }
}

class DesignTimeRoleDuplicatedCodeRule : DesignTimeRoleDuplicatedAttributeRule("code", "Code") {
    override val info = RuleInfo(
        id = "JmixDesignTimeRoleDuplicatedCode",
        name = "Duplicated resource role code",
        description = "Reports a resource role whose code another resource role of the module, the modules it " +
            "depends on or its add-ons also has.",
        defaultSeverity = Severity.ERROR,
    )
}

class DesignTimeRoleDuplicatedNameRule : DesignTimeRoleDuplicatedAttributeRule("name", "Name") {
    override val info = RuleInfo(
        id = "JmixDesignTimeRoleDuplicatedName",
        name = "Duplicated resource role name",
        description = "Reports a resource role whose name another resource role of the module, the modules it " +
            "depends on or its add-ons also has.",
        defaultSeverity = Severity.WARNING,
    )
}
