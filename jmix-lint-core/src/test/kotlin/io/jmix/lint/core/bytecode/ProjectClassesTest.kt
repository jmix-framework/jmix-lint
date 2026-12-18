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

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import javassist.ClassPool
import javassist.CtField
import javassist.CtNewMethod
import javassist.bytecode.LineNumberAttribute
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

@Retention(AnnotationRetention.RUNTIME)
annotation class SampleMarker

@SampleMarker
open class SampleBase

class SampleSubclass : SampleBase()

class EnhanceableEntity {
    var name: String? = null

    override fun equals(other: Any?): Boolean = other is EnhanceableEntity && other.name == name
}

class ProjectClassesTest {

    private val testClassesDir: Path = Path.of(SampleSubclass::class.java.protectionDomain.codeSource.location.toURI())

    private val classes = ProjectClasses(listOf(testClassesDir), classpath = emptyList())

    @Test
    fun `lists the project classes`() {
        assertTrue(SampleSubclass::class.java.name in classes.names)
        assertTrue(SampleBase::class.java.name in classes.names)
    }

    @Test
    fun `reads annotations by name`() {
        assertTrue(SampleMarker::class.java.name in classes.annotationNames(SampleBase::class.java.name))
        assertTrue(SampleMarker::class.java.name !in classes.annotationNames(SampleSubclass::class.java.name))
    }

    @Test
    fun `reads the superclass name`() {
        assertEquals(SampleBase::class.java.name, classes.superclassName(SampleSubclass::class.java.name))
    }

    @Test
    fun `returns nothing for unknown classes`() {
        assertEquals(emptySet<String>(), classes.annotationNames("com.company.Missing"))
        assertNull(classes.superclassName("com.company.Missing"))
    }

    @Test
    fun `reads dependencies from the classpath and the JDK, not from the running JVM`(@TempDir dependencyDir: Path) {
        // A dependency class named like a class the test JVM has loaded, but an interface. Inside Gradle,
        // the JVM's own classes are Gradle's and the build plugins'.
        val name = ProjectClassesTest::class.java.name
        ClassPool(true).makeInterface(name).writeFile(dependencyDir.toString())

        val classes = ProjectClasses(classesDirs = emptyList(), classpath = listOf(dependencyDir))

        assertTrue(classes.find(name)!!.isInterface)
        assertNull(classes.find(SampleBase::class.java.name))
        assertNotNull(classes.find("java.util.UUID"))
    }

    @Test
    fun `ignores members added by entity enhancement`(@TempDir enhancedDir: Path) {
        // Enhance a compiled class the way the Jmix and EclipseLink enhancers do: marker interface,
        // generated fields and methods. The enhancer's Javassist 3.24 compiles methods without line
        // numbers; newer Javassist versions add them.
        val pool = ClassPool(true).apply { insertClassPath(testClassesDir.toString()) }
        val ctClass = pool.get(EnhanceableEntity::class.java.name)
        ctClass.addInterface(pool.makeInterface("io.jmix.core.entity.JmixEntityEntryEnhanced"))
        ctClass.addField(CtField.make("private Object _persistence_session;", ctClass))
        ctClass.addMethod(CtNewMethod.make("public Object __getEntityEntry() { return null; }", ctClass))
        val hashCode = CtNewMethod.make("public int hashCode() { return 1; }", ctClass)
        hashCode.methodInfo.codeAttribute.attributes.removeIf { it is LineNumberAttribute }
        ctClass.addMethod(hashCode)
        ctClass.addMethod(CtNewMethod.make("public String toString() { return \"x\"; }", ctClass))
        ctClass.writeFile(enhancedDir.toString())

        val enhanced = ProjectClasses(listOf(enhancedDir), classpath = emptyList()).find(EnhanceableEntity::class.java.name)!!

        assertTrue(enhanced.isEnhanced)
        assertEquals(listOf("name"), enhanced.fields.map { it.name })
        // toString has line numbers, so only a source check can tell it was generated (rules do that)
        assertEquals(setOf("getName", "setName", "equals", "toString"), enhanced.methods.map { it.name }.toSet())
    }

    @Test
    fun `reports the Javassist version loaded at runtime`() {
        val expected = System.getProperty("jmixLint.javassistVersion") ?: return
        assertTrue(ProjectClasses.libraryVersion.startsWith(expected.removeSuffix("-GA"))) {
            "Expected Javassist $expected but ${ProjectClasses.libraryVersion} is loaded"
        }
    }
}
