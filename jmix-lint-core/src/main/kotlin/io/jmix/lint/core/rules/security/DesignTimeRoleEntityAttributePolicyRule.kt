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

/** Port of Studio's `DesignTimeRoleEntityAttributePolicyInspection`. */
class DesignTimeRoleEntityAttributePolicyRule : Rule {

    override val info = RuleInfo(
        id = "JmixDesignTimeRoleEntityAttributePolicy",
        name = "Invalid entity attribute policy in a resource role",
        description = "Reports an attribute that @EntityAttributePolicy annotations of a resource role give both " +
            "VIEW and MODIFY access for the same entity class.",
        defaultSeverity = Severity.INFO,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses.filter { it.isResourceRole }.flatMap { role ->
            val policies = role.policyAnnotations(Security.ENTITY_ATTRIBUTE_POLICY)
            policies.mapNotNull { it.annotation.className("entityClass") }.distinct().flatMap { entityClass ->
                val ofEntity = policies.filter { it.annotation.className("entityClass") == entityClass }
                val view = ofEntity.filter { it.annotation.enumConstant("action") == "VIEW" }
                val modify = ofEntity.filter { it.annotation.enumConstant("action") == "MODIFY" }
                val viewAttributes = view.flatMap { it.values("attributes") }
                modify.flatMap { it.values("attributes") }.filter { it in viewAttributes }.map { attribute ->
                    val anchor = view.first()
                    finding(
                        "Attribute $attribute cannot be VIEW and MODIFY at the same time.",
                        context.locateAnnotation(anchor.method, anchor.typeName, anchor.index),
                        "${role.displayName}@$entityClass.$attribute",
                        hint = "MODIFY includes VIEW: remove `$attribute` from the VIEW policy.",
                    )
                }
            }
        }
}
