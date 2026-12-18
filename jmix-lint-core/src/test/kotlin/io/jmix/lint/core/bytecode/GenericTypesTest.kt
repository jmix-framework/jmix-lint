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

import io.jmix.lint.core.bytecode.JvmType.ArrayType
import io.jmix.lint.core.bytecode.JvmType.ClassType
import io.jmix.lint.core.bytecode.JvmType.Primitive
import io.jmix.lint.core.bytecode.JvmType.Variable
import io.jmix.lint.core.bytecode.JvmType.Wildcard
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Path

class GenericTypesTest {

    private val testClassesDir: Path = Path.of(GenericTypesTest::class.java.protectionDomain.codeSource.location.toURI())

    // The Java test sources are compiled to their own directory
    private val javaClassesDir: Path = Path.of(
        Class.forName("$PACKAGE.GtSamples").protectionDomain.codeSource.location.toURI(),
    )

    private val classes = ProjectClasses(listOf(testClassesDir, javaClassesDir).distinct(), classpath = emptyList())

    private fun info(simpleName: String): ClassInfo = classes.find("$PACKAGE.$simpleName")!!

    private fun type(simpleName: String, vararg arguments: JvmType) = ClassType("$PACKAGE.$simpleName", arguments.toList())

    @Test
    fun `binds the type variables of the supertypes`() {
        val hierarchy = classes.hierarchy(info("GtTextField")).associateBy { it.classInfo.simpleName }

        val textField = type("GtTextField")
        val string = ClassType("java.lang.String")
        assertEquals(mapOf("C" to textField, "V" to string), hierarchy.getValue("GtField").bindings)
        assertEquals(
            mapOf("E" to type("GtField\$ChangeEvent", textField, string), "V" to string),
            hierarchy.getValue("GtHasValue").bindings,
        )
        assertEquals(listOf("GtTextField", "GtField", "Object", "GtHasValue"), hierarchy.keys.toList())
    }

    @Test
    fun `puts the type arguments into inherited methods`() {
        val hasValue = classes.hierarchy(info("GtTextField")).single { it.classInfo.simpleName == "GtHasValue" }
        val parameter = hasValue.classInfo.methods.single { it.name == "addValueListener" }.genericParameterTypes.single()

        assertEquals(
            type("GtListener", Wildcard(type("GtField\$ChangeEvent", type("GtTextField"), ClassType("java.lang.String")), isLower = true)),
            parameter.substitute(hasValue.bindings),
        )
    }

    @Test
    fun `leaves the type variables of a raw supertype unbound`() {
        val hierarchy = classes.hierarchy(info("GtRawField")).associateBy { it.classInfo.simpleName }

        assertEquals(emptyMap<String, JvmType>(), hierarchy.getValue("GtField").bindings)
        assertEquals(type("GtField\$ChangeEvent", Variable("C"), Variable("V")), hierarchy.getValue("GtHasValue").bindings["E"])
        assertEquals(ClassType("$PACKAGE.GtListener"), info("GtRawField").methods.single().genericParameterTypes.single())
    }

    @Test
    fun `tells functional interfaces as Studio counts their abstract methods`() {
        assertTrue(classes.isFunctionalInterface(type("GtFunction")))
        assertTrue(classes.isFunctionalInterface(type("GtListener")))
        assertTrue(classes.isFunctionalInterface(type("GtWithDefault")))
        assertFalse(classes.isFunctionalInterface(type("GtTwoMethods")))
        assertFalse(classes.isFunctionalInterface(type("GtComparing")))
        assertFalse(classes.isFunctionalInterface(type("GtTextField")))
        assertFalse(classes.isFunctionalInterface(ClassType("com.company.Missing")))
    }

    @Test
    fun `gives the parameter types of the functional method with the type arguments`() {
        val field = classes.hierarchy(info("GtTextField")).single { it.classInfo.simpleName == "GtField" }
        val renderer = field.classInfo.methods.single { it.name == "setRenderer" }.genericParameterTypes.single().substitute(field.bindings)

        assertEquals(type("GtFunction", type("GtTextField"), ClassType("java.lang.String")), renderer)
        assertEquals(listOf(type("GtTextField")), classes.functionalParameterTypes(renderer))
        assertNull(classes.functionalParameterTypes(Variable("T")))
    }

    @Test
    fun `takes a wildcard type argument for its bound as Java parameterizes a lambda`() {
        val event = type("GtValueEvent")
        assertEquals(listOf(event), classes.functionalParameterTypes(type("GtListener", Wildcard(event, isLower = true))))
        assertEquals(listOf(type("GtTextField")), classes.functionalParameterTypes(type("GtListener", Wildcard(type("GtTextField"), isLower = false))))
        // An unbounded one is the erasure of the type variable
        assertEquals(listOf(ClassType("java.lang.Object")), classes.functionalParameterTypes(type("GtListener", Wildcard(null, isLower = false))))
        assertEquals(listOf(event), classes.functionalParameterTypes(type("GtBoundedListener", Wildcard(null, isLower = false))))
        // Only a type argument of the functional interface, not one nested in it
        val nested = type("GtListener", ClassType("java.util.List", listOf(Wildcard(event, isLower = false))))
        assertEquals(listOf(ClassType("java.util.List", listOf(Wildcard(event, isLower = false)))), classes.functionalParameterTypes(nested))
    }

    @Test
    fun `erases the type variables of raw types as Studio's raw substitutor does`() {
        assertEquals(listOf(ClassType("java.lang.Object")), classes.functionalParameterTypes(type("GtFunction")))
        assertEquals(listOf(type("GtValueEvent")), classes.functionalParameterTypes(type("GtBoundedListener")))
        assertEquals(type("GtFunction"), classes.rawIfGeneric(type("GtFunction", Variable("C"), ClassType("java.lang.String"))))
        assertEquals(
            type("GtFunction", type("GtTextField"), ClassType("java.lang.String")),
            classes.rawIfGeneric(type("GtFunction", type("GtTextField"), ClassType("java.lang.String"))),
        )
        assertEquals(ClassType("java.lang.Object"), classes.rawIfGeneric(Variable("T")))
        // A wildcard bounded by a type variable makes the type raw too; an unbounded one doesn't
        assertEquals(type("GtListener"), classes.rawIfGeneric(type("GtListener", Wildcard(Variable("C"), isLower = true))))
        assertEquals(type("GtListener", Wildcard(null, isLower = false)), classes.rawIfGeneric(type("GtListener", Wildcard(null, isLower = false))))
        // A type argument with a type variable is raw itself, and doesn't make the type it is an argument of raw
        assertEquals(
            type("GtFunction", type("GtListener"), ClassType("java.lang.String")),
            classes.rawIfGeneric(type("GtFunction", type("GtListener", Variable("C")), ClassType("java.lang.String"))),
        )
    }

    @Test
    fun `reads arrays, primitives and nested classes`() {
        val matrix = info("GtArrays").methods.single { it.name == "matrix" }

        assertEquals(ArrayType(ArrayType(Primitive("int"))), matrix.genericReturnType)
        assertEquals("int[][]", matrix.genericReturnType.rawName)
        val (names, lists) = matrix.genericParameterTypes
        assertEquals("java.lang.String[]", names.rawName)
        assertEquals(ArrayType(ClassType("java.util.List", listOf(Wildcard(ClassType("java.lang.Number"), isLower = false)))), lists)
        assertEquals("$PACKAGE.GtField.ChangeEvent", type("GtField\$ChangeEvent").rawText)
        assertNull(Variable("T").rawName)
    }

    private companion object {
        const val PACKAGE = "io.jmix.lint.core.bytecode.generics"
    }
}
