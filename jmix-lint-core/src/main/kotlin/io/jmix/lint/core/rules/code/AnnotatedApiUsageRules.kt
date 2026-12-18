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
import io.jmix.lint.core.Hints
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Location
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.AnnotationInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.LocalVariable
import io.jmix.lint.core.bytecode.MemberInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.finding

/**
 * Port of Studio's `JmixAnnotationsUsageInspection`: a declaration in application code that names a class
 * marked with [annotationName], on the class itself or on its package. Studio checks annotations,
 * supertypes, and the types of fields, parameters, local variables and method results; calls and type
 * arguments aren't checked. Classes in [frameworkPackage] are Jmix's own and aren't checked.
 */
abstract class AnnotatedApiUsageRule(
    private val annotationName: String,
    private val message: String,
    private val frameworkPackage: String,
) : Rule {

    override fun check(context: LintContext): List<Finding> {
        val usages = Usages(context)
        return context.classes.projectClasses
            .filter { !it.packageName.startsWith(frameworkPackage) && !it.simpleName.endsWith("package-info") }
            .flatMap { usages.of(it) }
            // A Kotlin property and its accessors, or a constructor property and its field, give one finding
            .distinctBy { if (it.location?.line != null) it.location else it.target }
    }

    private inner class Usages(private val context: LintContext) {
        private val annotatedTypes = HashMap<String, Boolean>()
        private val annotatedPackages = HashMap<String, Boolean>()

        fun of(classInfo: ClassInfo): List<Finding> {
            val findings = mutableListOf<Finding>()
            fun report(typeName: String, location: Location?, place: String) {
                findings += finding(message, location, "${classInfo.displayName}@$place:$typeName", hint = hint(typeName))
            }
            fun reportAnnotations(annotations: List<AnnotationInfo>, place: String, locate: (String) -> Location?) =
                annotations.filter { isAnnotated(it.typeName) }.forEach { report(it.typeName, locate(it.typeName), place) }

            reportAnnotations(classInfo.annotations, "class") { context.locateAnnotation(classInfo, it) }
            (listOfNotNull(classInfo.superclassName) + classInfo.interfaceNames).filter(::isAnnotated).forEach {
                report(it, locateInHeader(classInfo, simpleName(it)), "supertype")
            }

            for (field in classInfo.fields.filter(::isInSource)) {
                reportAnnotations(field.annotations, field.name) { context.locateAnnotation(field, it) }
                if (isAnnotated(field.typeName)) {
                    report(field.typeName, context.locateIdentifier(field, simpleName(field.typeName)), field.name)
                }
            }

            // Constructors too: not those of anonymous and local classes, whose parameters are captured values
            for (method in (classInfo.methods + classInfo.constructors).filter(::isInSource)) {
                val place = method.name + method.descriptor
                reportAnnotations(method.annotations, place) { context.locateAnnotation(method, it) }
                val types = listOf(method.returnTypeName) + parameterTypes(method) +
                    method.parameterAnnotations.flatten().map { it.typeName }
                // Each use of a type in the declaration is a finding of its own, at its own place
                val occurrences = HashMap<String, Int>()
                types.filter(::isAnnotated).forEach { type ->
                    val identifier = simpleName(type)
                    val occurrence = occurrences.getOrDefault(identifier, 0).also { occurrences[identifier] = it + 1 }
                    report(type, context.locateIdentifier(method, identifier, occurrence), place)
                }
            }

            // The implicit parameter `it` of a Kotlin lambda has no declaration to report, as in Studio
            for (variable in classInfo.localVariables.filter { isAnnotated(it.typeName) && !(classInfo.isKotlin && it.name == "it") }) {
                report(variable.typeName, locate(classInfo, variable), "${variable.methodName}:${variable.name}")
            }
            return findings
        }

        /**
         * The type of a local variable on the line of its first value; the type in its declaration above, if
         * it is declared without a value; a Kotlin variable can leave its type out: then the variable's name.
         */
        private fun locate(classInfo: ClassInfo, variable: LocalVariable): Location? {
            val identifier = simpleName(variable.typeName)
            context.locateIdentifier(classInfo, variable.line, identifier)?.takeIf { it.column != null }?.let { return it }
            val line = variable.line
            if (line != null) {
                enclosingDeclarationStart(classInfo, variable, line)
                    ?.let { context.locateVariableDeclaration(classInfo, line, it, identifier, variable.name) }
                    ?.let { return it }
            }
            return context.locateIdentifier(classInfo, variable.line, variable.name)
        }

        /** The first line of the method or constructor that declares the variable, a Java lambda's included. */
        private fun enclosingDeclarationStart(classInfo: ClassInfo, variable: LocalVariable, line: Int): Int? {
            val methodName = variable.methodName.takeUnless { it.startsWith(LAMBDA_PREFIX) }
                ?: variable.methodName.removePrefix(LAMBDA_PREFIX).substringBefore('$')
            return (classInfo.methods + classInfo.constructors).filter { it.name == methodName }
                .mapNotNull { context.sources.declaration(it) }
                .firstOrNull { line in it.startLine..it.endLine }
                ?.startLine
        }

        /** An anonymous class has no declaration of its own: its constructor's line, then the lines after it. */
        private fun locateInHeader(classInfo: ClassInfo, identifier: String): Location? {
            val location = context.locateIdentifier(classInfo, identifier)
            if (location?.line != null) return location
            val line = classInfo.constructors.firstNotNullOfOrNull { it.firstLine }
            return context.locateIdentifier(classInfo, line, identifier, ANONYMOUS_HEADER_LINES)
        }

        /** Parameters as written in the source: an enum's constructor has two added by the compiler. */
        private fun parameterTypes(method: MethodInfo): List<String> =
            if (method.name == "<init>" && method.declaringClass.isEnum) method.parameterTypeNames.drop(2) else method.parameterTypeNames

        /** Written in the source: not a method a compiler adds, such as those of a Kotlin data class. */
        private fun isInSource(member: MemberInfo): Boolean = context.sources.declaration(member) != null

        /** Which class, or its package, is marked with the annotation. */
        fun hint(typeName: String): String {
            val name = typeName.substringBefore('[')
            val type = context.classes.find(name)
            val annotation = "@" + annotationName.substringAfterLast('.')
            return if (type == null || type.hasAnnotation(annotationName)) {
                "`${Hints.className(name)}` is marked $annotation."
            } else {
                "`${Hints.className(name)}` is in the package `${type.packageName}`, which is marked $annotation."
            }
        }

        fun isAnnotated(typeName: String): Boolean {
            val name = typeName.substringBefore('[')
            if (name in PRIMITIVES) return false
            return annotatedTypes.getOrPut(name) {
                val type = context.classes.find(name) ?: return@getOrPut false
                type.hasAnnotation(annotationName) || annotatedPackages.getOrPut(type.packageName) {
                    context.classes.find(type.packageName + ".package-info")?.hasAnnotation(annotationName) == true
                }
            }
        }
    }

    private fun simpleName(typeName: String): String = typeName.substringBefore('[').substringAfterLast('.').substringAfterLast('$')

    private companion object {
        val PRIMITIVES = setOf("void", "boolean", "byte", "char", "short", "int", "long", "float", "double")

        /** Java compiles a lambda to a method named `lambda$<enclosing method>$<n>`. */
        const val LAMBDA_PREFIX = "lambda$"

        /** How many lines the start of an anonymous class may span until its supertype is found. */
        const val ANONYMOUS_HEADER_LINES = 3
    }
}

class InternalElementUsageRule internal constructor(frameworkPackage: String) : AnnotatedApiUsageRule(
    "io.jmix.core.annotation.Internal",
    "Usage of this element in the application code is not recommended. It's a part of internal API and may be " +
        "changed or removed in the future.",
    frameworkPackage,
) {
    constructor() : this(JMIX_PACKAGE)

    override val info = RuleInfo(
        id = "JmixInternalElementUsage",
        name = "Usage of Jmix @Internal elements",
        description = "Reports application code that uses a Jmix class marked @Internal, on the class or on its " +
            "package: in an annotation, a supertype, or the type of a field, parameter, local variable or " +
            "method result.",
        defaultSeverity = Severity.INFO,
    )
}

class ExperimentalElementUsageRule internal constructor(frameworkPackage: String) : AnnotatedApiUsageRule(
    "io.jmix.core.annotation.Experimental",
    "This is a part of experimental API which may be changed or removed in the future. Use at your own risk.",
    frameworkPackage,
) {
    constructor() : this(JMIX_PACKAGE)

    override val info = RuleInfo(
        id = "JmixExperimentalElementUsage",
        name = "Usage of Jmix @Experimental elements",
        description = "Reports application code that uses a Jmix class marked @Experimental, on the class or on " +
            "its package: in an annotation, a supertype, or the type of a field, parameter, local variable or " +
            "method result.",
        defaultSeverity = Severity.INFO,
    )
}

/** Studio doesn't check Jmix's own code. */
private const val JMIX_PACKAGE = "io.jmix"
