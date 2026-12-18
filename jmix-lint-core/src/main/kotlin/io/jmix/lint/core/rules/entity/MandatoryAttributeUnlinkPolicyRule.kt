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
import io.jmix.lint.core.bytecode.MemberInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Jpa
import io.jmix.lint.core.jmix.Validation
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.members

class MandatoryAttributeUnlinkPolicyRule : Rule {

    override val info = RuleInfo(
        id = "JmixMandatoryAttributeUnlinkPolicy",
        name = "Mandatory attribute with UNLINK delete policy",
        description = "Reports a mandatory to-one reference (@NotNull, nullable = false or optional = false) " +
            "with the UNLINK delete policy. Unlinking sets it to null, which violates the not-null " +
            "constraint of its column.",
        defaultSeverity = Severity.ERROR,
    )

    /** In the order Studio reports them. */
    private val mandatoryMarkers = listOf(
        Marker(Validation.NOT_NULL[0]),
        Marker(Validation.NOT_NULL[1]),
        *Jpa.COLUMN.map { Marker(it, Jpa.NULLABLE) }.toTypedArray(),
        *Jpa.JOIN_COLUMN.map { Marker(it, Jpa.NULLABLE) }.toTypedArray(),
        *Jpa.MANY_TO_ONE.map { Marker(it, Jpa.OPTIONAL) }.toTypedArray(),
        *Jpa.ONE_TO_ONE.map { Marker(it, Jpa.OPTIONAL) }.toTypedArray(),
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isJmixEntity }
            .flatMap { it.members }
            .flatMap { member ->
                problems(member).map { finding(it, context.locate(member), member.displayName, severity(member), HINT) }
            }

    /**
     * [Severity.ERROR] when the mapping makes the column NOT NULL (`nullable = false`, `optional = false`): the
     * database rejects the unlinking when the referenced entity is deleted. With only `@NotNull` the column may allow
     * null.
     */
    private fun severity(member: MemberInfo): Severity =
        if (mandatoryMarkers.drop(2).any { it.isPresentOn(member) }) Severity.ERROR else Severity.WARNING

    private fun problems(member: MemberInfo): List<String> {
        val unlinkAnnotations = listOf(Jmix.ON_DELETE, Jmix.ON_DELETE_INVERSE)
            .mapNotNull { member.annotation(it) }
            .filter { it.enumConstant("value") == Jmix.DELETE_POLICY_UNLINK }
        if (unlinkAnnotations.isEmpty() || !isOwnedToOneReference(member)) return emptyList()
        val marker = mandatoryMarkers.firstOrNull { it.isPresentOn(member) } ?: return emptyList()
        return unlinkAnnotations.map {
            "${marker.presentation} is incompatible with @${it.shortName}(DeletePolicy.UNLINK): unlinking sets " +
                "the attribute to null and violates the not-null constraint of its column"
        }
    }

    /** Only the owning side of a to-one reference has the foreign key column that UNLINK clears. */
    private fun isOwnedToOneReference(member: MemberInfo): Boolean {
        val relation = member.annotation(*Jpa.MANY_TO_ONE, *Jpa.ONE_TO_ONE) ?: return false
        return relation.string(Jpa.MAPPED_BY).isNullOrBlank()
    }

    private companion object {
        const val HINT = "Use DeletePolicy.DENY to keep the referenced entity while it is referred to, or " +
            "DeletePolicy.CASCADE to delete the referring ones with it; or make the reference optional."
    }

    private class Marker(private val annotation: String, private val attribute: String? = null) {
        val presentation: String = "@" + annotation.substringAfterLast('.') + (attribute?.let { "($it = false)" } ?: "")

        fun isPresentOn(member: MemberInfo): Boolean {
            val found = member.annotation(annotation) ?: return false
            return attribute == null || found.boolean(attribute) == false
        }
    }
}
