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
import io.jmix.lint.core.Hints
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.members
import io.jmix.lint.core.jmix.scopeClasses

/**
 * Port of Studio's `UnknownPropertyDatatypeInspection`: a `@PropertyDatatype` id that no `@DatatypeDef` class of the
 * module or of its compile classpath (Jmix's datatypes in `jmix-core`, add-ons, the modules it depends on) has. An
 * empty id means no datatype, as in Jmix. Studio reports it at `ERROR` level.
 */
class UnknownPropertyDatatypeRule : Rule {

    override val info = RuleInfo(
        id = "JmixUnknownPropertyDatatype",
        name = "Unknown datatype in @PropertyDatatype",
        description = "Reports a @PropertyDatatype id that no @DatatypeDef class of the module, the modules it " +
            "depends on or its libraries has.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val usages = context.classes.projectClasses.flatMap { it.members }.mapNotNull { member ->
            val id = member.annotation(Jmix.PROPERTY_DATATYPE)?.string(VALUE)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            member to id
        }
        if (usages.isEmpty()) return emptyList()
        val known = context.scopeClasses(Jmix.DATATYPE_DEF).mapNotNullTo(HashSet()) { it.info.annotation(Jmix.DATATYPE_DEF)?.string(ID) }
        return usages.filter { (_, id) -> id !in known }.map { (member, id) ->
            finding(
                "Datatype '$id' not found",
                context.locateAnnotation(member, Jmix.PROPERTY_DATATYPE, 0, VALUE),
                "${member.displayName}@PropertyDatatype",
                hint = Hints.alternatives(id, known, "datatype ids"),
            )
        }
    }

    private companion object {
        const val VALUE = "value"
        const val ID = "id"
    }
}
