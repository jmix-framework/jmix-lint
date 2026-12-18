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
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Spring
import io.jmix.lint.core.jmix.idField
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.isJpaEntity

class RepositoryIdTypeRule : Rule {

    override val info = RuleInfo(
        id = "JmixRepositoryIdType",
        name = "Data repository ID type does not match entity ID type",
        description = "Reports data repositories whose identifier type argument differs from the type of the " +
            "entity's ID attribute, e.g. JmixDataRepository<Customer, String> for an entity with a UUID id.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            .filter { it.isInterface }
            .mapNotNull { repository ->
                val arguments = classes.typeArguments(repository, Jmix.JMIX_DATA_REPOSITORY)
                    ?: classes.typeArguments(repository, Spring.REPOSITORY)
                    ?: return@mapNotNull null
                val entity = arguments.getOrNull(0)?.let(classes::find)
                    ?.takeIf { it.isJmixEntity || it.isJpaEntity }
                    ?: return@mapNotNull null
                val declaredIdType = arguments.getOrNull(1) ?: return@mapNotNull null
                val entityIdType = classes.idField(entity)?.typeName ?: return@mapNotNull null
                if (boxed(declaredIdType) == boxed(entityIdType)) return@mapNotNull null
                finding(message(declaredIdType, entity, entityIdType), context.locate(repository), repository.displayName)
            }
    }

    private fun message(declaredIdType: String, entity: ClassInfo, entityIdType: String): String =
        "Repository ID type \"${simpleName(declaredIdType)}\" does not match ID attribute type of the " +
            "\"${entity.simpleName}\" entity (\"${simpleName(entityIdType)}\")"

    private fun simpleName(typeName: String): String = typeName.substringAfterLast('.').substringAfterLast('$')

    private fun boxed(typeName: String): String = PRIMITIVES[typeName] ?: typeName

    private companion object {
        val PRIMITIVES = mapOf(
            "boolean" to "java.lang.Boolean", "byte" to "java.lang.Byte", "char" to "java.lang.Character",
            "short" to "java.lang.Short", "int" to "java.lang.Integer", "long" to "java.lang.Long",
            "float" to "java.lang.Float", "double" to "java.lang.Double",
        )
    }
}
