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

import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    `java-library`
    // The engine runs inside Gradle, so it is compiled with Gradle's own Kotlin version.
    `embedded-kotlin`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        // The plugin runs on the Kotlin standard library of the Gradle that runs the build, which can be
        // older than the Kotlin it is compiled with. Kotlin 2.0 is embedded in Gradle 8.11 and 8.12.
        apiVersion.set(KotlinVersion.KOTLIN_2_0)
        languageVersion.set(KotlinVersion.KOTLIN_2_0)
        // Kotlin warns that 2.0 is deprecated; it stays until the oldest supported Gradle moves on.
        freeCompilerArgs.add("-Xsuppress-version-warnings")
    }
}

tasks.jar {
    manifest {
        attributes(mapOf("Implementation-Title" to "Jmix Lint", "Implementation-Version" to project.version))
    }
}

val javassistVersion = providers.gradleProperty("javassistVersion").get()
val junitVersion = providers.gradleProperty("junitVersion").get()
val jakartaPersistenceVersion = providers.gradleProperty("jakartaPersistenceVersion").get()
val jakartaValidationVersion = providers.gradleProperty("jakartaValidationVersion").get()

dependencies {
    // Relocated inside the Gradle plugin jar, so it never clashes with the io.jmix plugin's Javassist
    implementation("org.javassist:javassist:$javassistVersion")

    // Annotations used by the rule fixtures; Jmix annotations are stubbed in the test sources
    testImplementation("jakarta.persistence:jakarta.persistence-api:$jakartaPersistenceVersion")
    testImplementation("jakarta.validation:jakarta.validation-api:$jakartaValidationVersion")
}

testing {
    suites {
        named<JvmTestSuite>("test") {
            useJUnitJupiter(junitVersion)
        }
    }
}

tasks.test {
    systemProperty("jmixLint.javassistVersion", javassistVersion)
    // Rule tests read the compiled fixtures and their sources
    systemProperty("jmixLint.projectDir", projectDir.absolutePath)
    systemProperty("jmixLint.testClassesDirs", sourceSets.test.get().output.classesDirs.asPath)
    systemProperty(
        "jmixLint.testSourceDirs",
        listOf("src/test/java", "src/test/kotlin").joinToString(File.pathSeparator) { file(it).absolutePath },
    )
    systemProperty("jmixLint.testResourceDirs", file("src/test/resources").absolutePath)
}
