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

package io.jmix.lint.core.bytecode

import javassist.bytecode.SignatureAttribute

/**
 * A type as the generic signatures of class files write it, with type arguments, type variables and wildcards: what
 * Studio reads from PSI for the classes of the classpath. Its values come from [ClassInfo.genericSupertypeTypes],
 * [MethodInfo.genericParameterTypes] and [MethodInfo.genericReturnType], and [ProjectClasses.hierarchy] puts the type
 * arguments of a class into the members it inherits.
 */
internal sealed interface JvmType {

    /**
     * The class of the type without its type arguments: a binary class name, a primitive type or an array of one of
     * them such as `int[]`. Null for a type variable or a wildcard, whose class isn't known.
     */
    val rawName: String?

    /** The type with the type variables that [bindings] has replaced by their values. */
    fun substitute(bindings: Map<String, JvmType>): JvmType

    /** The type as Java writes it without type arguments, with dots in nested class names (Studio's canonical text). */
    val rawText: String

    data class ClassType(val name: String, val arguments: List<JvmType> = emptyList()) : JvmType {
        override val rawName: String get() = name
        override val rawText: String get() = name.replace('$', '.')

        override fun substitute(bindings: Map<String, JvmType>): JvmType =
            if (arguments.isEmpty() || bindings.isEmpty()) this else ClassType(name, arguments.map { it.substitute(bindings) })

        override fun toString(): String =
            if (arguments.isEmpty()) rawText else arguments.joinToString(", ", "$rawText<", ">")
    }

    data class Variable(val name: String) : JvmType {
        override val rawName: String? get() = null
        override val rawText: String get() = name
        override fun substitute(bindings: Map<String, JvmType>): JvmType = bindings[name] ?: this
        override fun toString(): String = name
    }

    /** `?`, `? extends bound` or, if [isLower], `? super bound`. */
    data class Wildcard(val bound: JvmType?, val isLower: Boolean) : JvmType {
        override val rawName: String? get() = null
        override val rawText: String get() = toString()

        override fun substitute(bindings: Map<String, JvmType>): JvmType =
            if (bound == null) this else Wildcard(bound.substitute(bindings), isLower)

        override fun toString(): String = when {
            bound == null -> "?"
            isLower -> "? super $bound"
            else -> "? extends $bound"
        }
    }

    data class ArrayType(val component: JvmType) : JvmType {
        override val rawName: String? get() = component.rawName?.let { "$it[]" }
        override val rawText: String get() = "${component.rawText}[]"
        override fun substitute(bindings: Map<String, JvmType>): JvmType = ArrayType(component.substitute(bindings))
        override fun toString(): String = "$component[]"
    }

    data class Primitive(val name: String) : JvmType {
        override val rawName: String get() = name
        override val rawText: String get() = name
        override fun substitute(bindings: Map<String, JvmType>): JvmType = this
        override fun toString(): String = name
    }

    companion object {
        private const val OBJECT = "java.lang.Object"
        private val PRIMITIVES = setOf("boolean", "byte", "char", "short", "int", "long", "float", "double", "void")

        fun of(type: SignatureAttribute.Type?): JvmType = when (type) {
            is SignatureAttribute.ClassType -> ClassType(binaryName(type), type.typeArguments.orEmpty().map(::of))
            is SignatureAttribute.TypeVariable -> Variable(type.name)
            is SignatureAttribute.ArrayType -> (1..type.dimension).fold(of(type.componentType)) { component, _ -> ArrayType(component) }
            is SignatureAttribute.BaseType -> Primitive(type.toString())
            else -> ClassType(OBJECT)
        }

        fun of(argument: SignatureAttribute.TypeArgument): JvmType = when (argument.kind) {
            '*' -> Wildcard(null, isLower = false)
            '+' -> Wildcard(of(argument.type), isLower = false)
            '-' -> Wildcard(of(argument.type), isLower = true)
            else -> of(argument.type)
        }

        /**
         * The binary name of a class type. Javassist splits a name at `$`, so a nested class, `Outer$Inner` or
         * `Outer<T>.Inner`, is a type whose declaring class is its outer class.
         */
        fun binaryName(type: SignatureAttribute.ClassType): String =
            type.declaringClass?.let { binaryName(it) + "$" + type.name } ?: type.name

        /** The type of an erased type name as a descriptor gives it, e.g. `int` or `java.lang.String[]`. */
        fun ofErased(typeName: String): JvmType = when {
            typeName.endsWith("[]") -> ArrayType(ofErased(typeName.removeSuffix("[]")))
            typeName in PRIMITIVES -> Primitive(typeName)
            else -> ClassType(typeName)
        }
    }
}

/** A class of the hierarchy of another, with the values of its type variables there (see [ProjectClasses.hierarchy]). */
internal class HierarchyClass(val classInfo: ClassInfo, val bindings: Map<String, JvmType>)
