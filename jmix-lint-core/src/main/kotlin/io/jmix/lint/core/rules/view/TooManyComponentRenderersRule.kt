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
import io.jmix.lint.core.Location
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.EnclosingMethods
import io.jmix.lint.core.bytecode.MethodCall
import io.jmix.lint.core.bytecode.MethodRef
import io.jmix.lint.core.bytecode.ObjectCreation
import io.jmix.lint.core.bytecode.StackValue
import io.jmix.lint.core.bytecode.bodyInstructions
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.Vaadin
import io.jmix.lint.core.jmix.isViewOrFragmentController

/**
 * Port of Studio's `TooManyColumnComponentRenderersInspection`: a grid with more than three `ComponentRenderer`s
 * in one source file. A renderer counts if it is created right in the argument of `addColumn` or added with
 * `addComponentColumn`, on a `Grid` held in a field, returned by a method without parameters or held in a
 * parameter or local variable, or created in a `@Supply(subject = "renderer")` method of a view or fragment for
 * a column of a grid of its descriptor (`to = "<grid id>.<column>"`).
 *
 * A field, a getter (by the property's name), another method without parameters and a grid id are one grid by
 * their name, so a field and the grid id of the same name are one grid, as in Studio. A parameter or local
 * variable is one grid within the method it is written in, lambdas and anonymous classes included: there the
 * compiler passes it in a parameter (Kotlin's `$grid`) or a field (Java's `val$grid`) of the lambda or class.
 * Kotlin's receiver variables of `apply`, `with` and `run` (`$this$...`) aren't counted: in the source the calls
 * have no receiver, and Studio doesn't count those.
 */
class TooManyComponentRenderersRule : Rule {

    override val info = RuleInfo(
        id = "JmixTooManyComponentRenderersInGrid",
        name = "Too many ComponentRenderers in grid",
        description = "Reports grids with more than 3 ComponentRenderers, which render a full component per cell; " +
            "LitRenderer or TextRenderer are lighter for simple cells.",
        defaultSeverity = Severity.INFO,
    )

    /** A grid: by [name] alone, or for a parameter or local variable, by its name in [method]. */
    private data class Grid(val name: String, val method: MethodRef? = null)

    private class Occurrence(val file: String, val grid: Grid, val location: Location?)

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        val controllers = ViewControllers(context)
        val enclosing = EnclosingMethods(classes)
        val grids = HashMap<String, Boolean>()
        fun isGrid(className: String): Boolean =
            grids.getOrPut(className) { classes.find(className)?.let { classes.isSubtype(it, Vaadin.GRID) } == true }

        val occurrences = classes.projectClasses.flatMap { classInfo ->
            val file = sourceFile(classInfo)
            val programmatic = classInfo.instructions.filterIsInstance<MethodCall>()
                .filter { it.name in COLUMN_METHODS && isGrid(it.ownerName) }
                .mapNotNull { call ->
                    val grid = grid(call, enclosing) ?: return@mapNotNull null
                    if (call.name == ADD_COMPONENT_COLUMN) return@mapNotNull Occurrence(file, grid, context.locate(call))
                    val renderer = call.arguments.firstOrNull() as? StackValue.Construction ?: return@mapNotNull null
                    if (renderer.className != Vaadin.COMPONENT_RENDERER) return@mapNotNull null
                    Occurrence(file, grid, context.locateIdentifier(classInfo, renderer.line, COMPONENT_RENDERER_NAME))
                }
            val supplied = if (classes.isViewOrFragmentController(classInfo)) supplied(context, controllers, classInfo, file) else emptyList()
            programmatic + supplied
        }
        return occurrences.groupBy { it.file to it.grid }
            .filterValues { it.size > MAX_COMPONENT_RENDERERS }
            .flatMap { (key, found) ->
                found.map { occurrence ->
                    finding(
                        "Grid '${key.second.name}' has ${found.size} ComponentRenderers (more than $MAX_COMPONENT_RENDERERS). " +
                            "ComponentRenderer renders a full component per cell; prefer LitRenderer or TextRenderer for simple cells.",
                        occurrence.location,
                        "${key.first}#${key.second.name}@${occurrence.location?.line}",
                    )
                }
            }
    }

    /** `ComponentRenderer`s created in `@Supply(subject = "renderer")` methods for columns of a grid of the descriptor. */
    private fun supplied(context: LintContext, controllers: ViewControllers, controller: ClassInfo, file: String): List<Occurrence> {
        val scope by lazy { controllers.scope(controller) }
        return controller.methods.mapNotNull { method ->
            val supply = method.annotation(FlowUi.SUPPLY) ?: return@mapNotNull null
            if (supply.string("subject") != RENDERER_SUBJECT) return@mapNotNull null
            val grid = supply.string("to")?.substringBefore('.')?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val element = scope?.byId(grid) ?: return@mapNotNull null
            if (element.name !in GRID_ELEMENTS) return@mapNotNull null
            val creation = context.classes.bodyInstructions(controller, method.name, method.descriptor)
                .filterIsInstance<ObjectCreation>()
                .firstOrNull { it.className == Vaadin.COMPONENT_RENDERER }
                ?: return@mapNotNull null
            Occurrence(file, Grid(grid), context.locate(creation))
        }
    }

    /** The grid a call is made on; null if it isn't known, `this` included. */
    private fun grid(call: MethodCall, enclosing: EnclosingMethods): Grid? {
        val here = MethodRef(call.declaringClass.name, call.methodName, call.methodDescriptor)
        return when (val receiver = call.receiver) {
            is StackValue.Field -> {
                val scope = enclosing.of(here)
                val captured = capturedVariable(receiver.name).takeIf { scope != here && receiver.ownerName == here.ownerName }
                if (captured != null) Grid(captured, scope) else Grid(receiver.name)
            }
            is StackValue.Local -> {
                val name = receiver.name ?: return null
                if (name == "this" || name.startsWith(KOTLIN_RECEIVER_PREFIX)) return null
                Grid(name.removePrefix("$"), enclosing.of(here))
            }
            is StackValue.CallResult -> receiver.method.takeIf { it.descriptor.startsWith("()") }?.let { Grid(propertyName(it.name)) }
            else -> null
        }
    }

    /** The variable a field of a lambda or anonymous class holds: Java's `val$grid`, Kotlin's `$grid`. */
    private fun capturedVariable(fieldName: String): String? = when {
        fieldName.startsWith(JAVA_CAPTURED_PREFIX) -> fieldName.removePrefix(JAVA_CAPTURED_PREFIX)
        fieldName.startsWith("$") && !fieldName.startsWith(KOTLIN_RECEIVER_PREFIX) && fieldName != "\$this" -> fieldName.removePrefix("$")
        else -> null
    }

    /** The property a getter reads (`getOrdersGrid` → `ordersGrid`, as `java.beans.Introspector` names it); else the method's name. */
    private fun propertyName(methodName: String): String {
        if (methodName.length <= 3 || !methodName.startsWith("get") || !methodName[3].isUpperCase()) return methodName
        val property = methodName.substring(3)
        return if (property.length > 1 && property[1].isUpperCase()) property else property[0].lowercaseChar() + property.substring(1)
    }

    private fun sourceFile(classInfo: ClassInfo): String {
        val fileName = classInfo.sourceFileName ?: return classInfo.name.substringBefore('$')
        return if (classInfo.packageName.isEmpty()) fileName else classInfo.packageName.replace('.', '/') + "/" + fileName
    }

    private companion object {
        const val MAX_COMPONENT_RENDERERS = 3
        const val ADD_COLUMN = "addColumn"
        const val ADD_COMPONENT_COLUMN = "addComponentColumn"
        const val RENDERER_SUBJECT = "renderer"
        const val COMPONENT_RENDERER_NAME = "ComponentRenderer"
        val COLUMN_METHODS = setOf(ADD_COLUMN, ADD_COMPONENT_COLUMN)
        val GRID_ELEMENTS = setOf("dataGrid", "treeDataGrid", "groupDataGrid")
        const val KOTLIN_RECEIVER_PREFIX = "\$this\$"
        const val JAVA_CAPTURED_PREFIX = "val\$"
    }
}
