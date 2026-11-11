import org.jetbrains.kotlin.gradle.dsl.JvmTarget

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
}
