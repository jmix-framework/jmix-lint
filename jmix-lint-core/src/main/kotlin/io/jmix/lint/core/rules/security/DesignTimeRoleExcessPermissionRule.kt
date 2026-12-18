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
import io.jmix.lint.core.jmix.policyAnnotations

/**
 * Port of Studio's `DesignTimeRoleExcessPermissionInspection`: the view policy is read by `viewIds`, as on
 * Studio's `feature/jmix-lint` branch.
 */
class DesignTimeRoleExcessPermissionRule : Rule {

    override val info = RuleInfo(
        id = "JmixDesignTimeRoleExcessPermission",
        name = "Excess permission",
        description = "Reports a policy annotation of a resource role that lists \"*\" together with other " +
            "values: @MenuPolicy, @ViewPolicy, @SpecificPolicy and " +
            "@EntityAttributePolicy attributes.",
        defaultSeverity = Severity.INFO,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses.filter { it.isResourceRole }.flatMap { role ->
            POLICY_ATTRIBUTES.flatMap { (typeName, attribute) ->
                role.policyAnnotations(typeName)
                    .filter { policy -> policy.values(attribute).let { "*" in it && it.size > 1 } }
                    .map { policy ->
                        finding(
                            "Policy contains \"*\" - other permissions are redundant.",
                            context.locateAnnotation(policy.method, typeName, policy.index),
                            "${policy.method.displayName}@${typeName.substringAfterLast('.')}:${policy.index}",
                        )
                    }
            }
        }

    private companion object {
        val POLICY_ATTRIBUTES = listOf(
            Security.MENU_POLICY to "menuIds",
            Security.VIEW_POLICY to "viewIds",
            Security.SPECIFIC_POLICY to "resources",
            Security.ENTITY_ATTRIBUTE_POLICY to "attributes",
        )
    }
}
