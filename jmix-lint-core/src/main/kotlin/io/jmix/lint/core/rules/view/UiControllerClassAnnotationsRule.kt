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

package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.isViewOrFragment

/**
 * Port of Studio's `UiControllerClassAnnotationsInspection` for Flow UI: `@EditedEntityContainer` or
 * `@LookupComponent` naming an id that the class's descriptor doesn't have, or on a class that isn't a view or
 * fragment. Both annotations are inherited, so a base class of views counts as a view, as on Studio's
 * `feature/jmix-lint` branch, and a class whose descriptor isn't found isn't checked for ids.
 */
class UiControllerClassAnnotationsRule : Rule {

    override val info = RuleInfo(
        id = "JmixUiControllerClassAnnotations",
        name = "UI Controller class annotations problems",
        description = "Reports @EditedEntityContainer and @LookupComponent naming an id that isn't in the " +
            "view descriptor, or used outside a Flow UI view or fragment class.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val controllers = ViewControllers(context)
        return context.classes.projectClasses.flatMap { classInfo ->
            ANNOTATIONS.flatMap { (annotationType, notFound) -> check(context, controllers, classInfo, annotationType, notFound) }
        }
    }

    private fun check(
        context: LintContext,
        controllers: ViewControllers,
        classInfo: ClassInfo,
        annotationType: String,
        notFound: String,
    ): List<Finding> {
        val annotation = classInfo.annotation(annotationType) ?: return emptyList()
        val location by lazy { context.locateAnnotation(classInfo, annotationType) }
        val target = "${classInfo.name}@${annotation.shortName}"
        val findings = mutableListOf<Finding>()
        val id = annotation.string("value")
        val scope = controllers.scope(classInfo)
        if (id != null && scope != null && scope.complete && scope.byId(id) == null) {
            val kind = if (annotationType == FlowUi.EDITED_ENTITY_CONTAINER) TargetHints.Kind.DATA_CONTAINER else TargetHints.Kind.COMPONENT
            findings += finding(notFound, location, target, hint = TargetHints.missingId(controllers, scope, id, kind))
        }
        if (!context.classes.isViewOrFragment(classInfo)) {
            // Jmix reads these annotations of views and fragments only
            findings += finding("This annotation can be used only in Jmix UI controllers", location, target, Severity.WARNING)
        }
        return findings
    }

    private companion object {
        val ANNOTATIONS = listOf(
            FlowUi.EDITED_ENTITY_CONTAINER to "Unable to find specified data container",
            FlowUi.LOOKUP_COMPONENT to "Unable to find specified component",
        )
    }
}
