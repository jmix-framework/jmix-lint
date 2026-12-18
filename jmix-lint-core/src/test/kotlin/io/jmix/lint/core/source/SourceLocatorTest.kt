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

package io.jmix.lint.core.source

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Location
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.MethodCall
import io.jmix.lint.core.bytecode.ObjectCreation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

class SourceLocatorTest {

    private val projectDir = Path.of(System.getProperty("jmixLint.projectDir"))
    private val sourceDirs = paths("jmixLint.testSourceDirs")
    private val context = LintContext(projectDir, paths("jmixLint.testClassesDirs"), sourceDirs)

    private val javaFile = "src/test/java/io/jmix/lint/fixtures/locations/LocatedJava.java"
    private val kotlinFile = "src/test/kotlin/io/jmix/lint/fixtures/locations/LocatedKotlin.kt"

    @Test
    fun `Java classes and members are located at their names, not at comments or parameters`() {
        val located = type("LocatedJava")

        assertEquals(at(javaFile, "LocatedJava {"), text(context.locate(located)))
        assertEquals(at(javaFile, "note, comment;"), text(context.locate(located.fields.single { it.name == "note" })))
        assertEquals(at(javaFile, "note, comment;", 6), text(context.locate(located.fields.single { it.name == "comment" })))
        val saves = located.methods.filter { it.name == "save" }
        assertEquals(at(javaFile, "save(String value)"), text(context.locate(saves.single { it.parameterTypeNames.size == 1 })))
        assertEquals(at(javaFile, "save(String value, int count)"), text(context.locate(saves.single { it.parameterTypeNames.size == 2 })))
        val inner = type("LocatedJava\$Inner")
        assertEquals(at(javaFile, "Inner {"), text(context.locate(inner)))
        assertEquals(at(javaFile, "run() {"), text(context.locate(inner.methods.single())))
        assertEquals(at(javaFile, "\"unused\""), text(context.locateString(located, "unused")))
    }

    @Test
    fun `instructions are located at the called method or created class`() {
        val instructions = type("LocatedJava").instructions

        val creation = instructions.filterIsInstance<ObjectCreation>().single { it.className == "java.util.ArrayList" }
        assertEquals(at(javaFile, "ArrayList<>()"), text(context.locate(creation)))
        val call = instructions.filterIsInstance<MethodCall>().single { it.name == "add" }
        assertEquals(at(javaFile, "add(value)"), text(context.locate(call)))
    }

    @Test
    fun `Kotlin properties, accessors, companion members and top-level functions`() {
        val located = type("LocatedKotlin")

        assertEquals(at(kotlinFile, "LocatedKotlin(val id"), text(context.locate(located)))
        assertEquals(at(kotlinFile, "id: Long"), text(context.locate(located.fields.single { it.name == "id" })))
        assertEquals(at(kotlinFile, "label: String"), text(context.locate(located.fields.single { it.name == "label" })))
        val getName = located.methods.single { it.name == "getName" }
        assertEquals(at(kotlinFile, "name: String"), text(context.locate(getName)))
        assertEquals(at(kotlinFile, "name: String"), text(context.locate(located.methods.single { it.name == "setName" })))
        assertEquals(at(kotlinFile, "size: Int"), text(context.locate(located.methods.single { it.name == "getSize" })))
        val rename = located.methods.single { it.name == "rename" }
        assertEquals(at(kotlinFile, "rename(value"), text(context.locate(rename)))
        // Companion constants and @JvmStatic functions are compiled into the outer class too
        assertEquals(at(kotlinFile, "TABLE ="), text(context.locate(located.fields.single { it.name == "TABLE" })))
        assertEquals(at(kotlinFile, "create()"), text(context.locate(located.methods.single { it.name == "create" })))
        val companion = type("LocatedKotlin\$Companion")
        assertEquals(at(kotlinFile, "object {"), text(context.locate(companion)))
        assertEquals(at(kotlinFile, "create()"), text(context.locate(companion.methods.single { it.name == "create" })))
        val facade = type("LocatedKotlinKt")
        assertEquals(at(kotlinFile, "topLevel(value"), text(context.locate(facade.methods.single { it.name == "topLevel" })))
        assertEquals(at(kotlinFile, "\"LOCATED\""), text(context.locateString(located, "LOCATED")))

        assertTrue(context.sources.declares(rename))
        assertFalse(context.sources.declares(getName))
    }

    private fun type(simpleName: String): ClassInfo =
        context.classes.find("io.jmix.lint.fixtures.locations.$simpleName") ?: error("No class $simpleName")

    private fun text(location: Location?): String = "${location?.file}:${location?.line}:${location?.column}"

    /** Position of [anchor], which must occur once in the file, plus [offset] characters. */
    private fun at(file: String, anchor: String, offset: Int = 0): String {
        val text = String(Files.readAllBytes(projectDir.resolve(file)))
        val index = text.indexOf(anchor)
        check(index >= 0 && text.indexOf(anchor, index + 1) < 0) { "'$anchor' must occur once in $file" }
        val position = index + offset
        val line = text.substring(0, position).count { it == '\n' } + 1
        val column = position - text.lastIndexOf('\n', position - 1)
        return "$file:$line:$column"
    }

    private fun paths(property: String): List<Path> =
        System.getProperty(property).split(File.pathSeparator).filter { it.isNotBlank() }.map { Path.of(it) }
}
