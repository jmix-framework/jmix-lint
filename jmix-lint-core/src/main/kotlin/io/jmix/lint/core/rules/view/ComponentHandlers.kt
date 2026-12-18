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

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.JvmType
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.Injection
import io.jmix.lint.core.jmix.Jmix
import io.jmix.lint.core.jmix.Spring
import io.jmix.lint.core.jmix.StudioMeta
import io.jmix.lint.core.jmix.Vaadin
import io.jmix.lint.core.resource.XmlElement

/**
 * What the class of a descriptor element lets a controller subscribe to, as Studio's `FlowSubscriptionDescriptionScanner`
 * reads it from the class and the classes it extends, and the type a handler's parameter must have, as Studio's
 * `FlowComponentLibrary.findExpectedSubscribeEventTypeFqn` decides. The type arguments of the class's supertypes are
 * put into the methods it inherits ([ProjectClasses.hierarchy]).
 */
internal class ComponentHandlers(context: LintContext, val library: ComponentLibrary) {

    /** An event the class publishes: the type of its listener's event, and the method that adds the listener. */
    class Event(val subject: String?, val type: JvmType, val methodName: String) {
        override fun toString(): String = "$methodName: $type" + (subject?.let { " ($it)" } ?: "")
    }

    /**
     * A delegate the class lets a controller install: the subject, the method's name without `set` or `add`, and the
     * functional interface the method takes, with the class's type arguments put in. [repeatable] for an `add` method.
     */
    class InstallPoint(val subject: String, val type: JvmType, val repeatable: Boolean, val methodName: String) {
        override fun toString(): String = "$subject: $type"
    }

    private val classes = context.classes

    private val events = HashMap<String, List<Event>>()

    private val installPoints = HashMap<String, List<InstallPoint>>()

    /**
     * The class whose handlers the element has, as Studio's `FlowComponentLibrary.findComponentClass` takes it: the
     * class a `fragment` or a generic `component` names, null if that isn't on the classpath; else the class Jmix
     * creates for it ([ComponentLibrary.createdClass]), mostly that of its description in the UI kits.
     */
    fun handlerClass(element: XmlElement): ClassInfo? {
        if (element.name == FRAGMENT || element.name == COMPONENT) {
            element.attribute(CLASS)?.trim()?.takeIf { it.isNotEmpty() }?.let { return library.find(it) }
        }
        return library.createdClass(element)
    }

    /**
     * The events of the class: for each public method of it and of its supertypes that returns a `Registration` or a
     * `Subscription` and takes one listener, the type of the event the listener gets, by the method's name. A method
     * that isn't public counts only for an event of a component (`ComponentEvent`). An event class marked
     * `@Internal` or `@StudioIgnore` isn't one, nor is a method marked `@StudioIgnore` or one it overrides. An
     * event has a subject, the method's name without `add`, only if another method has the same event type.
     */
    fun events(componentClass: ClassInfo): List<Event> = events.getOrPut(componentClass.name) {
        val declared = LinkedHashMap<String, JvmType>()
        val ignored = HashSet<Pair<String, Int>>()
        for (ancestor in classes.hierarchy(componentClass)) {
            for (method in ancestor.classInfo.methods) {
                if (method.isPrivate) continue
                if (method.returnTypeName != Vaadin.REGISTRATION && method.returnTypeName != Jmix.SUBSCRIPTION) continue
                val parameter = method.genericParameterTypes.singleOrNull()?.substitute(ancestor.bindings) as? JvmType.ClassType ?: continue
                val eventType = eventType(parameter) as? JvmType.ClassType ?: continue
                val eventClass = classes.find(eventType.name) ?: continue
                if (isEventClass(classes, eventClass.name) != true ||
                    eventClass.hasAnnotation(Jmix.INTERNAL, StudioMeta.IGNORE) ||
                    (!method.isPublic && !classes.isSubtype(eventClass, Vaadin.COMPONENT_EVENT))
                ) {
                    continue
                }
                val signature = method.name to method.parameterTypeNames.size
                if (signature in ignored) continue
                if (method.hasAnnotation(StudioMeta.IGNORE)) {
                    ignored += signature
                    continue
                }
                declared[method.name] = eventType
            }
        }
        val counts = declared.values.groupingBy { it }.eachCount()
        declared.map { (methodName, type) ->
            Event(if (counts.getValue(type) > 1) removeSetterPrefix(methodName) else null, type, methodName)
        }
    }

    /**
     * The type the parameter of a handler of the element's events must have, as Studio's
     * `findExpectedSubscribeEventTypeFqn` gives it: null if one of the events, or of those with the [subject] if it
     * isn't blank, has a type [eventType] fits ([isCompatible]), or the class or its events aren't known; else the
     * raw type of the first one, such as `com.vaadin.flow.component.ClickEvent`.
     */
    fun expectedEventType(element: XmlElement, subject: String?, eventType: JvmType): String? {
        val componentClass = handlerClass(element) ?: return null
        val all = events(componentClass)
        val candidates = if (subject.isNullOrBlank()) all else all.filter { it.subject == subject }
        if (candidates.isEmpty() || candidates.any { isCompatible(eventType, it.type) }) return null
        return candidates.first().type.rawText
    }

    /** The types of the events of the element's class, of those with [subject] if it isn't blank, as in source. */
    fun eventTypeNames(element: XmlElement, subject: String?): List<String> {
        val componentClass = handlerClass(element) ?: return emptyList()
        val all = events(componentClass)
        val candidates = if (subject.isNullOrBlank()) all else all.filter { it.subject == subject }
        return candidates.map { it.type.rawText }.distinct()
    }

    /**
     * The delegates of the class, as Studio's `FlowInstallPointDescriptionScanner` finds them in it and its supertypes:
     * the public methods named `set*` or `add*`, but not `*Listener` (except the listeners of a grid's editor), that
     * take one functional interface and return nothing, a `Registration` or a `Subscription`, or are the generators of
     * a grid column; not deprecated, injected or marked `@StudioIgnore`, nor one a method marked so overrides. A
     * subject the class has, one of its supertypes has again, and the supertype's comes later, unless it comes from an
     * `add` method. Studio takes a generic class raw, so its delegates are raw where they have a type variable
     * ([ProjectClasses.rawIfGeneric]): `SerializableFunction<T, String>` of a `DataGrid` takes an `Object`.
     */
    fun installPoints(componentClass: ClassInfo): List<InstallPoint> = installPoints.getOrPut(componentClass.name) {
        val points = LinkedHashMap<String, InstallPoint>()
        val ignored = HashSet<Pair<String, Int>>()
        val raw = componentClass.typeParameterNames.isNotEmpty()
        val isGridEditor = classes.hierarchy(componentClass).any { it.classInfo.name in GRID_EDITORS }
        for (ancestor in classes.hierarchy(componentClass)) {
            for (method in ancestor.classInfo.methods) {
                if (method.hasAnnotation(DEPRECATED, *Injection.FIELD_ANNOTATIONS)) continue
                val returnType = method.returnTypeName
                if (returnType != Vaadin.REGISTRATION && returnType != Jmix.SUBSCRIPTION && returnType != VOID &&
                    !isGridColumnGenerator(componentClass, method.name)
                ) {
                    continue
                }
                if (!method.isPublic) continue
                val isSetter = SETTER_PATTERN.matches(method.name)
                val isAdder = ADD_PATTERN.matches(method.name)
                if (!isSetter && !isAdder && !(isGridEditor && method.name in GRID_EDITOR_METHODS)) continue
                val declared = method.genericParameterTypes.singleOrNull() ?: continue
                val parameter = if (raw) classes.rawIfGeneric(declared) else declared.substitute(ancestor.bindings)
                if (!classes.isFunctionalInterface(parameter)) continue
                val subject = method.name.substring(3).replaceFirstChar { it.lowercaseChar() }
                if (points[subject]?.repeatable == true) continue
                val signature = method.name to method.parameterTypeNames.size
                if (signature in ignored) continue
                if (method.hasAnnotation(StudioMeta.IGNORE)) {
                    ignored += signature
                    continue
                }
                points[subject] = InstallPoint(subject, parameter, isAdder, method.name)
            }
        }
        points.values.toList()
    }

    /**
     * The method a delegate of the [subject] is installed with, as Studio's `findInstallPointBaseMethodBySubject` finds
     * it: without a subject, the one the class declares with `@InstallSubject`; then `add<Subject>` taking one
     * functional interface, or if there is no method of that name, `set<Subject>` taking one. Null if there is none.
     */
    fun installationPoint(componentClass: ClassInfo, subject: String?): MethodInfo? {
        val name = subject?.takeIf { it.isNotEmpty() }
            ?: componentClass.annotation(FlowUi.INSTALL_SUBJECT)?.string(VALUE)?.takeIf { it.isNotEmpty() }
            ?: return null
        val capitalized = name.replaceFirstChar { it.uppercaseChar() }
        val methods = classes.hierarchy(componentClass).flatMap { it.classInfo.methods }
        val adders = methods.filter { it.name == "add$capitalized" }
        if (adders.isNotEmpty()) return adders.firstOrNull(::takesFunctionalInterface)
        return methods.firstOrNull { it.name == "set$capitalized" && takesFunctionalInterface(it) }
    }

    /** The method a path such as `dataGrid.@editor` names: `get<Name>`, else `add<Name>`, as Studio finds it. */
    fun pathInstallationPoint(componentClass: ClassInfo, name: String): MethodInfo? {
        val capitalized = name.replaceFirstChar { it.uppercaseChar() }
        val methods = classes.hierarchy(componentClass).flatMap { it.classInfo.methods }
        return methods.firstOrNull { it.name == "get$capitalized" } ?: methods.firstOrNull { it.name == "add$capitalized" }
    }

    /**
     * True if a delegate can't be installed with the method, as Studio's `isInvalidInstallationPoint` decides: it
     * returns something other than nothing or a `Registration` (but for the generators of a grid column), or doesn't
     * take exactly one functional interface.
     */
    fun isInvalidInstallationPoint(method: MethodInfo): Boolean =
        (method.returnTypeName != VOID && method.returnTypeName != Vaadin.REGISTRATION && method.name !in GRID_COLUMN_GENERATORS) ||
            !takesFunctionalInterface(method)

    /**
     * The parameter types a delegate of the element must have, as Studio's `findExpectedInstallParameterTypeFqn`
     * gives them: null if one of the delegates, or of those of the [subject] if it isn't blank, takes parameters that
     * [parameterTypes] fit ([isCompatible]), or the class or its delegates aren't known; else those of the first one,
     * such as `(com.vaadin.flow.component.button.Button)`.
     */
    fun expectedParameterTypes(element: XmlElement, subject: String?, parameterTypes: List<JvmType>): String? {
        val componentClass = handlerClass(element) ?: return null
        val all = installPoints(componentClass)
        val candidates = if (subject.isNullOrBlank()) all else all.filter { it.subject == subject }
        val signatures = candidates.mapNotNull { classes.functionalParameterTypes(it.type) }
        if (signatures.isEmpty()) return null
        if (signatures.any { signature ->
                signature.size == parameterTypes.size && signature.zip(parameterTypes).all { (expected, actual) -> isCompatible(actual, expected) }
            }
        ) {
            return null
        }
        return signatures.first().joinToString(", ", "(", ")") { it.rawText }
    }

    private fun takesFunctionalInterface(method: MethodInfo): Boolean =
        method.genericParameterTypes.singleOrNull()?.let(classes::isFunctionalInterface) == true

    private fun isGridColumnGenerator(componentClass: ClassInfo, methodName: String): Boolean =
        methodName in GRID_COLUMN_GENERATORS && GRID_COLUMNS.any { classes.isSubtype(componentClass, it) }

    /**
     * True if a handler's parameter of type [actual] fits [expected], as Studio's `isCompatibleParameterType` decides:
     * the same raw class, or one extends the other, either way. A type whose class isn't known, such as a type
     * variable, a wildcard, an array, a primitive type or a class that isn't on the classpath, fits anything.
     */
    fun isCompatible(actual: JvmType, expected: JvmType): Boolean {
        if (actual.rawName != null && actual.rawName == expected.rawName) return true
        val actualClass = (actual as? JvmType.ClassType)?.let { classes.find(it.name) } ?: return true
        val expectedClass = (expected as? JvmType.ClassType)?.let { classes.find(it.name) } ?: return true
        return classes.isSubtype(actualClass, expectedClass.name) || classes.isSubtype(expectedClass, actualClass.name)
    }

    /**
     * The event type of a listener type, as Studio's `EventsPsiUtils.getEventType` takes it: for a declarative
     * listener (`SelectionListener`) that is a functional interface, the first class type parameter of the first method
     * its class declares; else the one type argument, or the bound of a wildcard one.
     */
    private fun eventType(listener: JvmType.ClassType): JvmType? {
        val listenerClass = classes.find(listener.name)
        if (listenerClass != null && classes.isSubtype(listenerClass, Vaadin.SELECTION_LISTENER)) {
            if (!classes.isFunctionalInterface(listener)) return null
            return listenerClass.methods.firstOrNull()?.genericParameterTypes?.firstOrNull { it is JvmType.ClassType || it is JvmType.Variable }
        }
        val argument = listener.arguments.singleOrNull() ?: return null
        return when (argument) {
            is JvmType.ClassType, is JvmType.Variable -> argument
            is JvmType.Wildcard -> argument.bound?.takeIf { it is JvmType.ClassType || it is JvmType.Variable }
            else -> null
        }
    }

    companion object {
        private const val VALUE = "value"
        private const val VOID = "void"
        private const val DEPRECATED = "java.lang.Deprecated"
        private val SETTER_PATTERN = Regex("set[A-Z]+\\p{Alnum}*(?<!Listener)")
        private val ADD_PATTERN = Regex("add[A-Z]+\\p{Alnum}*(?<!Listener)")
        private val GRID_EDITOR_METHODS = setOf("addOpenListener", "addCancelListener", "addCloseListener", "addSaveListener")
        private val GRID_EDITORS = setOf(
            "com.vaadin.flow.component.grid.editor.Editor", "io.jmix.flowui.component.grid.editor.DataGridEditor",
            "io.jmix.groupgridflowui.kit.vaadin.grid.editor.Editor",
        )
        private val GRID_COLUMNS = listOf("com.vaadin.flow.component.grid.Grid\$Column", "io.jmix.groupgridflowui.kit.vaadin.grid.Grid\$Column")
        private val GRID_COLUMN_GENERATORS = setOf("setClassNameGenerator", "setPartNameGenerator", "setTooltipGenerator", "setGroupTooltipGenerator")
        private const val FRAGMENT = "fragment"
        private const val COMPONENT = "component"
        private const val CLASS = "class"
        private const val EVENT_OBJECT = "java.util.EventObject"
        private const val OBJECT = "java.lang.Object"
        private val PRIMITIVES = setOf("boolean", "byte", "char", "short", "int", "long", "float", "double")

        /**
         * True if the type is an event class as Studio's `EventsPsiUtils.isEventClass` decides: a concrete class named
         * `*Event` that extends `EventObject` or Spring's `ApplicationEvent`, or a Vaadin `SelectionEvent`. Null if
         * that can't be decided because a class of its hierarchy isn't on the classpath.
         */
        fun isEventClass(classes: ProjectClasses, typeName: String): Boolean? {
            if (typeName in PRIMITIVES || typeName.endsWith("[]")) return false
            val eventClass = classes.find(typeName) ?: return null
            val superclasses = classes.superclasses(eventClass)
            val named = !eventClass.isAbstract && !eventClass.isInterface && typeName.endsWith("Event")
            if (named && superclasses.any { it.name == EVENT_OBJECT || it.name == Spring.APPLICATION_EVENT }) return true
            if (classes.isSubtype(eventClass, Vaadin.SELECTION_EVENT)) return true
            val top = superclasses.lastOrNull() ?: eventClass
            return if (top.superclassName == null || top.superclassName == OBJECT) false else null
        }

        /** The name of a method without `add` or `set`, decapitalized, as Studio's `removeSetterPrefix`. */
        fun removeSetterPrefix(name: String): String =
            if (name.startsWith("add") || name.startsWith("set")) name.substring(3).replaceFirstChar { it.lowercaseChar() } else name
    }
}
