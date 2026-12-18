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

package io.jmix.lint.gradle

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.util.zip.ZipFile

/** The published jar carries the licence, and a notice of Javassist, which it bundles (DESIGN.md, "Packaging"). */
class PluginJarTest {

    @Test
    fun `the published jar has the licence and a notice of the library it bundles`() {
        val jar = File(System.getProperty("jmixLint.testRepo"), "io/jmix/lint/jmix-lint-gradle-plugin").walk()
            .filter { it.isFile && it.name.endsWith(".jar") && !it.name.endsWith("-sources.jar") && !it.name.endsWith("-javadoc.jar") }
            .maxBy { it.lastModified() }

        ZipFile(jar).use { zip ->
            fun text(name: String): String = zip.getEntry(name)?.let { zip.getInputStream(it).reader().readText() }.orEmpty()

            val licence = text("META-INF/LICENSE.txt")
            assertTrue("Apache License" in licence && "Version 2.0, January 2004" in licence) { "${jar.name}: $licence" }
            val notice = text("META-INF/NOTICE.txt")
            assertTrue("Javassist" in notice && "io.jmix.lint.shaded.javassist" in notice) { "${jar.name}: $notice" }
            // The relocated classes are those the notice is about
            assertTrue(zip.getEntry("io/jmix/lint/shaded/javassist/ClassPool.class") != null) { jar.name }
        }
    }
}
