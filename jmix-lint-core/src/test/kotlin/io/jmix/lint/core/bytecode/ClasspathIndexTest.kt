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
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ClasspathIndexTest {

    private val markerDescriptor = "L" + SampleMarker::class.java.name.replace('.', '/') + ";"

    private fun classBytes(type: Class<*>): ByteArray =
        type.getResourceAsStream(type.simpleName + ".class")!!.use { it.readBytes() }

    @Test
    fun `reads the names of a class and its superclass from the constant pool`() {
        val header = ConstantPoolScanner(listOf(markerDescriptor)).scan(classBytes(SampleBase::class.java))

        assertNotNull(header)
        assertEquals(SampleBase::class.java.name, header!!.name)
        assertEquals("java.lang.Object", header.superclassName)
        assertEquals(true, header.mentionsAny)
        assertEquals(SampleBase::class.java.name, ConstantPoolScanner(listOf(markerDescriptor)).scan(classBytes(SampleSubclass::class.java))?.superclassName)
    }

    @Test
    fun `a class file cut short at any length is not a class file`() {
        val scanner = ConstantPoolScanner(listOf(markerDescriptor))
        for (type in listOf(SampleBase::class.java, SampleSubclass::class.java, EnhanceableEntity::class.java)) {
            val bytes = classBytes(type)
            for (length in 0 until bytes.size) {
                // Either null or the header, never an exception
                scanner.scan(bytes.copyOf(length))
            }
        }
    }

    @Test
    fun `a jar with a class file cut short still gives the other classes`(@TempDir dir: Path) {
        val jar = dir.resolve("broken.jar")
        val base = classBytes(SampleBase::class.java)
        ZipOutputStream(Files.newOutputStream(jar)).use { zip ->
            zip.putNextEntry(ZipEntry("a/Broken.class"))
            zip.write(base.copyOf(base.size / 3))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(SampleBase::class.java.name.replace('.', '/') + ".class"))
            zip.write(base)
            zip.closeEntry()
        }

        val index = ClasspathIndex(listOf(jar), emptyList(), setOf(SampleMarker::class.java.name))

        assertEquals(listOf(SampleBase::class.java.name), index.annotatedWith(SampleMarker::class.java.name).map { it.name })
    }
}
