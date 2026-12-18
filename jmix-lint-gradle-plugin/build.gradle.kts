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
    `kotlin-dsl`
    id("com.gradle.plugin-publish") version "2.2.1"
    id("com.gradleup.shadow") version "9.6.1"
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

val javassistVersion = providers.gradleProperty("javassistVersion").get()
val junitVersion = providers.gradleProperty("junitVersion").get()

dependencies {
    implementation(project(":jmix-lint-core"))
    testImplementation(gradleTestKit())
}

// Published to the Gradle Plugin Portal with `publishPlugins`, as the io.jmix plugin is (see AGENTS.md, "Releasing")
gradlePlugin {
    website = "https://www.jmix.io"
    vcsUrl = "https://github.com/jmix-framework/jmix-lint"
    plugins {
        register("jmixLint") {
            id = "io.jmix.lint"
            implementationClass = "io.jmix.lint.gradle.JmixLintPlugin"
            displayName = "Jmix Lint"
            description = "Checks Jmix projects with a subset of the Jmix Studio inspections"
            tags = listOf("jmix", "lint", "static-analysis", "code-quality")
        }
    }
}

// The published plugin is a single shaded jar: the engine and its libraries are bundled, and Javassist
// is relocated so it can't clash with the Javassist that the io.jmix plugin puts on the build classpath.
tasks.shadowJar {
    archiveClassifier.set("")
    // Let the Kotlin module metadata transformer see every file; real duplicates fail the build instead.
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    failOnDuplicateEntries = true
    exclude("META-INF/maven/**")
    relocate("javassist", "io.jmix.lint.shaded.javassist")
    // The licence, and a notice of Javassist, which the jar bundles (DESIGN.md, "Packaging")
    from(rootDir.resolve("LICENSE.txt")) { into("META-INF") }
    from(layout.projectDirectory.file("NOTICE.txt")) { into("META-INF") }
    dependencies {
        // Provided by Gradle at runtime
        exclude(dependency("org.jetbrains.kotlin:.*"))
        exclude(dependency("org.jetbrains:annotations"))
    }
    manifest {
        attributes(mapOf("Implementation-Title" to "Jmix Lint", "Implementation-Version" to project.version))
    }
}

// TestKit tests load the shaded jar, so they exercise the relocation too.
tasks.pluginUnderTestMetadata {
    pluginClasspath.setFrom(tasks.shadowJar)
}

// A local repository for tests that resolve the plugin the way users do, from published metadata.
val functionalTestRepo = layout.buildDirectory.dir("functional-test-repo").get().asFile

publishing {
    repositories {
        maven {
            name = "functionalTest"
            url = uri(functionalTestRepo)
        }
        // The Jmix repository, with the properties the io.jmix plugin's build uses for it
        providers.gradleProperty("jmixUploadUrl").orNull?.let { uploadUrl ->
            maven {
                name = "jmixUpload"
                url = uri(uploadUrl)
                isAllowInsecureProtocol = uploadUrl.startsWith("http://")
                providers.gradleProperty("jmixUploadUser").orNull?.let { user ->
                    credentials {
                        username = user
                        password = providers.gradleProperty("jmixUploadPassword").orNull
                    }
                }
            }
        }
    }
}

testing {
    suites {
        named<JvmTestSuite>("test") {
            useJUnitJupiter(junitVersion)
        }
    }
}

tasks.test {
    dependsOn("publishAllPublicationsToFunctionalTestRepository")
    inputs.files(tasks.shadowJar)
        .withPropertyName("pluginJar")
        .withNormalizer(ClasspathNormalizer::class.java)
    systemProperty("jmixLint.testRepo", functionalTestRepo.absolutePath)
    systemProperty("jmixLint.version", project.version.toString())
    systemProperty("jmixLint.javassistVersion", javassistVersion)
    systemProperty(
        "jmixLint.jakartaPersistenceVersion",
        providers.gradleProperty("jakartaPersistenceVersion").get(),
    )
}
