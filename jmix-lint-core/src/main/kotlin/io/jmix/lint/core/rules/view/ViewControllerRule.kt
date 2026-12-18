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
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.inferredViewId
import io.jmix.lint.core.bytecode.GenericType
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.Vaadin
import io.jmix.lint.core.jmix.isViewOrFragmentController
import io.jmix.lint.core.jmix.scopeClasses

/**
 * Port of Studio's `JmixFlowViewController` inspection:
 *
 * - a view or fragment controller of the module whose `@Route` value another controller of the module or of its
 *   compile classpath (the modules it depends on, add-ons) also has, as Studio searches the module with its
 *   dependencies and libraries. The finding names the first such controller, the module's own first;
 * - a fragment controller that extends `Fragment` directly with a type argument that isn't the class of the
 *   component its descriptor's `content` has, or a superclass or interface of it. The class is the one the UI kits
 *   describe the component with ([ComponentLibrary]); a component, or a class, that isn't known isn't compared.
 */
class ViewControllerRule : Rule {

    override val info = RuleInfo(
        id = "JmixFlowViewController",
        name = "View controller semantics",
        description = "Reports view controllers whose @Route value is already used by another view of the " +
            "module, the modules it depends on or its add-ons, and fragment controllers whose content type isn't " +
            "the component of the descriptor's content.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> = duplicatedRoutes(context) + fragmentContentTypes(context)

    private fun duplicatedRoutes(context: LintContext): List<Finding> {
        val classes = context.classes
        val routes = context.scopeClasses(Vaadin.ROUTE)
            .filter { classes.isViewOrFragmentController(it.info) }
            .mapNotNull { controller ->
                val route = controller.info.annotation(Vaadin.ROUTE)?.string("value")?.takeIf { it.isNotBlank() }
                route?.let { it to controller }
            }
        return routes.groupBy({ it.first }, { it.second })
            .filterValues { it.size > 1 }
            .flatMap { (route, controllers) ->
                controllers.filter { it.isOwn }.map { controller ->
                    val other = controllers.first { it.info.name != controller.info.name }
                    // Jmix registers the route of one of them: the other view can't be navigated to. A view with the
                    // id of the other replaces it, as an application replaces a view of an add-on.
                    val replaces = controller.info.inferredViewId != null && controller.info.inferredViewId == other.info.inferredViewId
                    finding(
                        "Duplicated @Route value \"$route\". See ${other.info.displayName}",
                        context.locate(controller.info),
                        controller.info.displayName,
                        if (replaces) Severity.WARNING else Severity.ERROR,
                    )
                }
            }
    }

    private fun fragmentContentTypes(context: LintContext): List<Finding> {
        val classes = context.classes
        val controllers = ViewControllers(context)
        val library by lazy { ComponentLibrary(context) }
        return classes.projectClasses.filter { it.superclassName == FlowUi.FRAGMENT }.mapNotNull { controller ->
            val contentTypeName = (controller.genericSupertypes.firstOrNull { it.name == FlowUi.FRAGMENT }
                ?.arguments?.firstOrNull() as? GenericType.TypeArgument.Named)?.name ?: return@mapNotNull null
            val descriptor = controllers.descriptor(controller) ?: return@mapNotNull null
            val content = descriptor.root.takeIf { it.name == FRAGMENT }?.children?.firstOrNull { it.name == CONTENT }
            val component = content?.children?.firstOrNull() ?: return@mapNotNull null
            val description = library.describe(component) ?: return@mapNotNull null
            val componentClass = description.classFqn?.let(library::find) ?: return@mapNotNull null
            val contentType = library.find(contentTypeName) ?: return@mapNotNull null
            if (classes.isSubtype(componentClass, contentType.name)) return@mapNotNull null
            val xmlType = description.xmlElement?.let { "$it : " }.orEmpty() + componentClass.simpleName
            finding(
                "Fragment content type (${contentType.simpleName}) and XML content type ($xmlType) don't match",
                context.locate(controller),
                controller.displayName,
            )
        }
    }

    private companion object {
        const val FRAGMENT = "fragment"
        const val CONTENT = "content"
    }
}
