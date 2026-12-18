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
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.isDtoEntity
import io.jmix.lint.core.jmix.isMandatory

class RedundantAnnotationRule : Rule {

    override val info = RuleInfo(
        id = "JmixRedundantAnnotation",
        name = "Redundant @JmixProperty annotation",
        description = "Reports @JmixProperty on a field of a DTO entity that doesn't use " +
            "annotatedPropertiesOnly, when the field isn't mandatory. Every field of such an entity is a " +
            "property already; @JmixProperty only adds mandatory = true.",
        defaultSeverity = Severity.INFO,
    )

    override fun check(context: LintContext): List<Finding> =
        context.classes.projectClasses
            .filter { it.isDtoEntity && it.annotation(Jmix.JMIX_ENTITY)?.boolean("annotatedPropertiesOnly") != true }
            .flatMap { it.fields }
            .filter { !it.isStatic && '$' !in it.name && it.hasAnnotation(Jmix.JMIX_PROPERTY) && !it.isMandatory }
            .map { field -> finding(message(field), context.locate(field), field.displayName) }

    private fun message(field: FieldInfo): String = "Field '${field.name}' has redundant @JmixProperty annotation"
}
