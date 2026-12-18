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
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.allAttributes
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.isJpaEntity
import io.jmix.lint.core.jmix.isMappedSuperclass
import io.jmix.lint.core.jmix.members

class InstanceNameRule : Rule {

    override val info = RuleInfo(
        id = "JmixInstanceName",
        name = "Instance name",
        description = "Reports an entity that declares no instance name: no @InstanceName of its own, " +
            "inherited, or on the entity it replaces. Without it, Jmix shows the entity id in lookups, " +
            "links and lists.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            .filter { it.isJmixEntity }
            .filter { entity ->
                val replaced = entity.annotation(Jmix.REPLACE_ENTITY)?.className("value")
                    ?.let(classes::find)
                    ?.takeIf { it.isJmixEntity }
                    ?: entity
                val needsInstanceName = replaced.isJpaEntity || (replaced.isJmixEntity && !replaced.isMappedSuperclass)
                needsInstanceName && !hasInstanceName(classes, entity) && !hasInstanceName(classes, replaced)
            }
            .map { finding("Missing InstanceName annotation", context.locate(it), it.displayName, hint = hint(classes, it)) }
    }

    /** The String attributes that may name an instance, those named so first. */
    private fun hint(classes: ProjectClasses, entity: ClassInfo): String {
        val candidates = classes.allAttributes(entity)
            .filter { it.typeName == "java.lang.String" && !it.isId }
            .map { it.name }
            .distinct()
            .sortedBy { name -> NAMING.indexOf(name).let { if (it < 0) NAMING.size else it } }
        val annotate = "Annotate the attribute that names an instance with @InstanceName, or a method with " +
            "@InstanceName and @DependsOnProperties."
        return if (candidates.isEmpty()) annotate else "$annotate String attributes: ${candidates.take(5).joinToString(", ") { "`$it`" }}."
    }

    private companion object {
        val NAMING = listOf("name", "title", "code", "number", "caption", "label", "email", "login", "username")
    }

    private fun hasInstanceName(classes: ProjectClasses, entity: ClassInfo): Boolean =
        (listOf(entity) + classes.superclasses(entity)).any { type -> type.members.any { it.hasAnnotation(Jmix.INSTANCE_NAME) } }
}
