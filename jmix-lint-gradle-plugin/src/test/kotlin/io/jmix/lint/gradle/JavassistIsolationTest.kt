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

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The io.jmix plugin puts an old Javassist on the build classpath. Jmix Lint must neither use it nor
 * upgrade it for the other plugins.
 *
 * Resolves the plugin from the published test repository (not the TestKit plugin classpath), so the
 * published metadata and Gradle's conflict resolution are tested too. Needs Maven Central.
 */
class JavassistIsolationTest {

    @TempDir
    lateinit var projectDir: File

    @Test
    fun `keeps its own Javassist when an older one is on the build classpath`() {
        val repo = System.getProperty("jmixLint.testRepo").replace('\\', '/')
        val version = System.getProperty("jmixLint.version")
        val javassistVersion = System.getProperty("jmixLint.javassistVersion").removeSuffix("-GA")

        projectDir.resolve("settings.gradle").writeText(
            """
            pluginManagement {
                repositories {
                    maven { url = uri('$repo') }
                    gradlePluginPortal()
                }
            }
            rootProject.name = 'sample'
            """.trimIndent()
        )
        projectDir.resolve("build.gradle").writeText(
            """
            buildscript {
                repositories { mavenCentral() }
                dependencies {
                    // The version the io.jmix plugin brings
                    classpath 'org.javassist:javassist:$OLD_JAVASSIST'
                }
            }

            plugins {
                id 'java'
                id 'io.jmix.lint' version '$version'
            }

            println 'Build classpath Javassist: ' + javassist.CtClass.getField('version').get(null)
            """.trimIndent()
        )
        projectDir.resolve("src/main/java/com/company/Customer.java").apply {
            parentFile.mkdirs()
            writeText("package com.company;\n\npublic class Customer {\n}\n")
        }

        val result = GradleRunner.create()
            .withProjectDir(projectDir)
            .withArguments("jmixLint", "--info", "--stacktrace")
            .forwardOutput()
            .build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":jmixLint")?.outcome)
        assertTrue(result.output.contains("Build classpath Javassist: ${OLD_JAVASSIST.removeSuffix("-GA")}")) {
            "Jmix Lint changed the Javassist version seen by other plugins"
        }
        assertTrue(result.output.contains("1 project classes, using Javassist $javassistVersion")) {
            "Jmix Lint didn't use its own Javassist $javassistVersion"
        }
    }

    private companion object {
        const val OLD_JAVASSIST = "3.24.1-GA"
    }
}
