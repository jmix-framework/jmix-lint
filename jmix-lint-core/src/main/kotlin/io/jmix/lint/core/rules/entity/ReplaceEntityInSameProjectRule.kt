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
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Spring
import io.jmix.lint.core.jmix.isJmixEntity
import io.jmix.lint.core.jmix.scopeClasses
import io.jmix.lint.core.jmix.scopeEntities

/**
 * Port of Studio's `ReplaceEntityInSameProjectInspection`: `@ReplaceEntity` naming an entity of an application
 * module of the project, a module with a `@SpringBootApplication` class. It is meant for entities of add-ons. The
 * replaced entity is looked up in the module itself and in the modules of the build that it depends on; the
 * application class and the entity of such a module can be in different class directories (Java and Kotlin).
 */
class ReplaceEntityInSameProjectRule : Rule {

    override val info = RuleInfo(
        id = "JmixReplaceEntityInSameProject",
        name = "Misuse of the @ReplaceEntity annotation",
        description = "Reports @ReplaceEntity naming an entity of an application module of the project (the module " +
            "itself or a module of the build it depends on, with a @SpringBootApplication class); it is meant for " +
            "add-on entities.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val replacing = context.classes.projectClasses.filter { it.isJmixEntity && it.hasAnnotation(Jmix.REPLACE_ENTITY) }
        if (replacing.isEmpty()) return emptyList()
        val applications = context.scopeClasses(Spring.SPRING_BOOT_APPLICATION).filter { it.inProjectModule }
        val ownIsApplication = applications.any { it.isOwn }
        val applicationModules = applications.mapNotNull { it.module }.toSet()
        val applicationEntities = context.scopeEntities()
            .filter { if (it.isOwn) ownIsApplication else it.module in applicationModules }
            .mapTo(HashSet()) { it.info.name }
        return replacing.mapNotNull { entity ->
            val replaced = entity.annotation(Jmix.REPLACE_ENTITY)?.className("value") ?: return@mapNotNull null
            if (replaced !in applicationEntities) return@mapNotNull null
            finding(
                "Entity should not replace an entity from the same project",
                context.locateAnnotation(entity, Jmix.REPLACE_ENTITY),
                "${entity.displayName}@ReplaceEntity",
            )
        }
    }
}
