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
import io.jmix.lint.core.bytecode.Descriptors
import io.jmix.lint.core.bytecode.MethodCall
import io.jmix.lint.core.bytecode.StackValue
import io.jmix.lint.core.bytecode.bodyInstructions
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Vaadin
import io.jmix.lint.core.jmix.isDataLoadCall

/**
 * Port of Studio's `DataLoadInGridColumnRendererInspection`: a data load (see [isDataLoadCall]) in a lambda
 * passed to a call that makes or configures a renderer: a constructor or method of a Vaadin `Renderer`, or a
 * method that returns one, such as `new ComponentRenderer<>(item -> ...)` or `LitRenderer.of(...).withProperty(
 * "x", item -> ...)`, and `Grid.addComponentColumn(item -> ...)`, which Vaadin implements as `addColumn(new
 * ComponentRenderer<>(...))`. Lambdas and anonymous classes nested in such a lambda count too; method references
 * and anonymous classes passed instead of a lambda don't, as in Studio.
 */
class DataLoadInGridColumnRendererRule : Rule {

    override val info = RuleInfo(
        id = "JmixDataLoadInGridColumnRenderer",
        name = "Data loading in grid column renderer",
        description = "Reports DataManager loads and JmixDataRepository reads inside lambdas passed to grid " +
            "column renderers: the renderer runs for every visible row.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        val renderers = HashMap<String, Boolean>()
        fun isRenderer(className: String): Boolean =
            renderers.getOrPut(className) { classes.find(className)?.let { classes.isSubtype(it, Vaadin.RENDERER) } == true }
        val grids = HashMap<String, Boolean>()
        fun isGrid(className: String): Boolean =
            grids.getOrPut(className) { classes.find(className)?.let { classes.isSubtype(it, Vaadin.GRID) } == true }

        return classes.projectClasses.flatMap { classInfo ->
            classInfo.instructions.asSequence()
                .filterIsInstance<MethodCall>()
                .filter {
                    isRenderer(it.ownerName) || isRenderer(Descriptors.returnTypeName(it.descriptor)) ||
                        it.name == ADD_COMPONENT_COLUMN && isGrid(it.ownerName)
                }
                .flatMap { call -> call.arguments.asSequence().filterIsInstance<StackValue.Lambda>() }
                .map { it.implementation }
                .filter { it.isLambdaBodyIn(classInfo.name) }
                .flatMap { lambda -> classes.bodyInstructions(classInfo, lambda.name, lambda.descriptor) }
                .filterIsInstance<MethodCall>()
                .filter { classes.isDataLoadCall(it) }
                .toList()
        }
            .map { call -> finding(MESSAGE, context.locate(call), "${call.displayName}@${call.line}") }
            .distinctBy { it.location to it.target }
    }

    private companion object {
        const val ADD_COMPONENT_COLUMN = "addComponentColumn"
        const val MESSAGE = "Data is loaded inside a grid column renderer. The renderer runs for every visible row, " +
            "which may cause performance problems."
    }
}
