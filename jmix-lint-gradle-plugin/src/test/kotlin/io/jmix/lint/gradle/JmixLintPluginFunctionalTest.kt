package io.jmix.lint.gradle

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class JmixLintPluginFunctionalTest {

    @TempDir
    lateinit var projectDir: File

    @BeforeEach
    fun createProject() {
        projectDir.resolve("settings.gradle").writeText("rootProject.name = 'sample'\n")
        projectDir.resolve("build.gradle").writeText(
            """
            plugins {
                id 'java'
                id 'io.jmix.lint'
            }

            // Stands in for the io.jmix plugin's entity enhancement, which runs before 'classes'.
            def enhance = tasks.register('enhanceJmixMain')
            tasks.named('classes') { dependsOn(enhance) }
            """.trimIndent()
        )
        projectDir.resolve("src/main/java/com/company/Customer.java").apply {
            parentFile.mkdirs()
            writeText("package com.company;\n\npublic class Customer {\n}\n")
        }
    }

    @Test
    fun `writes JSON and SARIF reports`() {
        val result = runner("jmixLint").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":jmixLint")?.outcome)
        val reportsDir = projectDir.resolve("build/reports/jmix-lint")
        assertTrue(reportsDir.resolve("jmix-lint.json").readText().contains("\"findings\": []"))
        assertTrue(reportsDir.resolve("jmix-lint.sarif").readText().contains("\"version\": \"2.1.0\""))
    }

    @Test
    fun `compiles the project but does not trigger entity enhancement`() {
        val result = runner("jmixLint").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":compileJava")?.outcome)
        assertNull(result.task(":enhanceJmixMain"))
        assertNull(result.task(":classes"))
    }

    @Test
    fun `finds compile and enhancement tasks registered after jmixLint was configured`() {
        // 'tasks.all' configures jmixLint as soon as it is registered, before the tasks below exist. Plugins
        // applied after io.jmix.lint (Kotlin, io.jmix) register their tasks at that point too.
        projectDir.resolve("build.gradle").writeText(
            """
            plugins {
                id 'java'
                id 'io.jmix.lint'
            }

            tasks.all { }
            tasks.register('compileKotlin')
            tasks.register('enhanceJmixMain')
            """.trimIndent()
        )

        val executed = runner("jmixLint", "enhanceJmixMain", "--configuration-cache").build().tasks.map { it.path }

        assertTrue(":compileKotlin" in executed) { executed.toString() }
        assertTrue(executed.indexOf(":enhanceJmixMain") < executed.indexOf(":jmixLintAnalyze")) { executed.toString() }
    }

    @Test
    fun `reuses the configuration cache, and the analysis is up to date on the second run`() {
        runner("jmixLint", "--configuration-cache").build()

        val second = runner("jmixLint", "--configuration-cache").build()

        assertTrue(second.output.contains("Reusing configuration cache."))
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(":jmixLintAnalyze")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, second.task(":jmixLint")?.outcome)
    }

    @Test
    fun `prints the findings on every run, also when the analysis is up to date or comes from the build cache`() {
        projectDir.resolve("settings.gradle")
            .appendText("buildCache { local { directory = new File(rootDir, 'build-cache') } }\n")
        writeMalformedMenu()

        val first = runner("jmixLint", "--build-cache").build()
        val second = runner("jmixLint", "--build-cache").build()
        projectDir.resolve("build").deleteRecursively()
        val third = runner("jmixLint", "--build-cache").build()

        assertEquals(TaskOutcome.SUCCESS, first.task(":jmixLintAnalyze")?.outcome)
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(":jmixLintAnalyze")?.outcome)
        assertEquals(TaskOutcome.FROM_CACHE, third.task(":jmixLintAnalyze")?.outcome)
        for (result in listOf(first, second, third)) {
            assertEquals(TaskOutcome.SUCCESS, result.task(":jmixLint")?.outcome)
            assertTrue(MALFORMED_MENU_FINDING.containsMatchIn(result.output)) { result.output }
            assertTrue(result.output.contains("0 errors, 1 warnings, 0 infos. Report: "))
        }
    }

    @Test
    fun `a failing run fails again without repeating the analysis`() {
        writeMalformedMenu()
        projectDir.resolve("build.gradle").appendText(
            "\njmixLint {\n    failOnSeverity = io.jmix.lint.core.Severity.WARNING\n}\n"
        )

        val first = runner("jmixLint").buildAndFail()
        val second = runner("jmixLint").buildAndFail()

        assertEquals(TaskOutcome.SUCCESS, first.task(":jmixLintAnalyze")?.outcome)
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(":jmixLintAnalyze")?.outcome)
        assertEquals(TaskOutcome.FAILED, second.task(":jmixLint")?.outcome)
        assertTrue(second.output.contains("[JmixLintMalformedXml]"))
        assertTrue(second.output.contains("Jmix Lint found 1 problem(s) with severity WARNING or higher"))
    }

    @Test
    fun `writes one report per module and names the module`() {
        projectDir.resolve("settings.gradle").writeText("rootProject.name = 'sample'\ninclude 'core'\n")
        projectDir.resolve("build.gradle").writeText("")
        val coreDir = projectDir.resolve("core")
        coreDir.resolve("build.gradle").apply {
            parentFile.mkdirs()
            writeText("plugins {\n    id 'java'\n    id 'io.jmix.lint'\n}\n")
        }
        coreDir.resolve("src/main/java/com/company/Order.java").apply {
            parentFile.mkdirs()
            writeText("package com.company;\n\npublic class Order {\n}\n")
        }

        val result = runner("jmixLint").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":core:jmixLint")?.outcome)
        val json = coreDir.resolve("build/reports/jmix-lint/jmix-lint.json").readText()
        assertTrue(json.contains("\"module\": \":core\""))
    }

    @Test
    fun `subprojects take the name length limits of the root project`() {
        val jakartaPersistence = System.getProperty("jmixLint.jakartaPersistenceVersion")
        projectDir.resolve("settings.gradle").writeText("rootProject.name = 'sample'\ninclude 'core'\n")
        projectDir.resolve("build.gradle").appendText("\njmixLint {\n    dbNameLengths = [main: 30]\n}\n")
        val coreDir = projectDir.resolve("core")
        coreDir.resolve("build.gradle").apply {
            parentFile.mkdirs()
            writeText(
                """
                plugins {
                    id 'java'
                    id 'io.jmix.lint'
                }

                repositories { mavenCentral() }
                dependencies { implementation 'jakarta.persistence:jakarta.persistence-api:$jakartaPersistence' }
                """.trimIndent()
            )
        }
        coreDir.resolve("src/main/java/io/jmix/core/metamodel/annotation/JmixEntity.java").apply {
            parentFile.mkdirs()
            writeText(
                "package io.jmix.core.metamodel.annotation;\n\n" +
                    "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\n" +
                    "public @interface JmixEntity {\n}\n"
            )
        }
        coreDir.resolve("src/main/java/com/company/entity/Order.java").apply {
            parentFile.mkdirs()
            writeText(
                """
                package com.company.entity;

                import io.jmix.core.metamodel.annotation.JmixEntity;
                import jakarta.persistence.Entity;
                import jakarta.persistence.Table;

                @JmixEntity
                @Entity
                @Table(name = "COMPANY_PURCHASE_ORDER_ARCHIVES")
                public class Order {
                }
                """.trimIndent()
            )
        }

        val result = runner(":core:jmixLint").build()

        // 31 characters: fine for the default of 63, too long for the root project's 30
        assertTrue(
            result.output.contains(
                "core/src/main/java/com/company/entity/Order.java:9:15: WARNING [JmixTableNameLength] The length of " +
                    "the table name is greater than the selected database identifiers length mode setting " +
                    "(31 > 30, data store 'main')"
            )
        ) { result.output }
    }

    @Test
    fun `reports entity problems with their source location`() {
        val jakartaPersistence = System.getProperty("jmixLint.jakartaPersistenceVersion")
        projectDir.resolve("build.gradle").appendText(
            """

            repositories { mavenCentral() }
            dependencies { implementation 'jakarta.persistence:jakarta.persistence-api:$jakartaPersistence' }
            """.trimIndent()
        )
        projectDir.resolve("src/main/java/io/jmix/core/metamodel/annotation/JmixEntity.java").apply {
            parentFile.mkdirs()
            writeText(
                "package io.jmix.core.metamodel.annotation;\n\n" +
                    "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\n" +
                    "public @interface JmixEntity {\n}\n"
            )
        }
        projectDir.resolve("src/main/java/com/company/entity/Customer.java").apply {
            parentFile.mkdirs()
            writeText(
                """
                package com.company.entity;

                import io.jmix.core.metamodel.annotation.JmixEntity;
                import jakarta.persistence.Column;
                import jakarta.persistence.Entity;

                @JmixEntity
                @Entity
                public class Customer {
                    @Column(name = "NAME")
                    private String name;
                }
                """.trimIndent()
            )
        }

        val warnings = runner("jmixLint").build()

        assertTrue(
            warnings.output.contains(
                "src/main/java/com/company/entity/Customer.java:9:14: WARNING [JmixEntityIdMissing] Entity has no id attribute"
            )
        )
        val json = projectDir.resolve("build/reports/jmix-lint/jmix-lint.json").readText()
        assertTrue(json.contains("\"ruleId\": \"JmixEntityIdMissing\""))
        assertTrue(json.contains("\"line\": 9"))
        assertTrue(json.contains("\"column\": 14"))

        projectDir.resolve("build.gradle").appendText(
            "\njmixLint {\n    failOnSeverity = io.jmix.lint.core.Severity.WARNING\n}\n"
        )
        val failure = runner("jmixLint").buildAndFail()

        assertTrue(failure.output.contains("Jmix Lint found 2 problem(s) with severity WARNING or higher"))
    }

    @Test
    fun `prints the number of suppressed findings and warns about unknown disabled rules`() {
        projectDir.resolve("src/main/resources/com/company/menu.xml").apply {
            parentFile.mkdirs()
            writeText(
                """
                <menu-config xmlns="http://jmix.io/schema/flowui/menu">
                    <!--suppress JmixDuplicatedMenuItem -->
                    <item id="customers"/>
                    <item id="customers"/>
                </menu-config>
                """.trimIndent() + "\n"
            )
        }
        projectDir.resolve("build.gradle").appendText("\njmixLint {\n    disabledRules.add('JmixTypo')\n}\n")

        val result = runner("jmixLint").build()

        assertTrue(result.output.contains("Jmix Lint: Unknown rule id 'JmixTypo' in disabledRules")) { result.output }
        assertTrue(
            result.output.contains("src/main/resources/com/company/menu.xml:4:11: WARNING [JmixDuplicatedMenuItem]")
        ) { result.output }
        assertFalse(result.output.contains("menu.xml:3:")) { result.output }
        assertTrue(result.output.contains("0 errors, 1 warnings, 0 infos, 1 suppressed. Report: ")) { result.output }
        val json = projectDir.resolve("build/reports/jmix-lint/jmix-lint.json").readText()
        assertTrue(json.contains("\"marker\": \"<!--suppress JmixDuplicatedMenuItem -->\"")) { json }
    }

    @Test
    fun `is not part of check by default`() {
        val result = runner("check").build()

        assertNull(result.task(":jmixLint"))
    }

    @Test
    fun `runs as part of check when runOnCheck is enabled`() {
        projectDir.resolve("build.gradle").appendText("\njmixLint {\n    runOnCheck = true\n}\n")

        val first = runner("check", "--configuration-cache").build()
        val second = runner("check", "--configuration-cache").build()

        assertEquals(TaskOutcome.SUCCESS, first.task(":jmixLint")?.outcome)
        assertTrue(second.output.contains("Reusing configuration cache."))
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(":jmixLintAnalyze")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, second.task(":jmixLint")?.outcome)
    }

    @Test
    fun `ignores generated resource directories in the build directory`() {
        // Like Vaadin's build/vaadin-generated: a plain directory added to the main resources and
        // written by a task that only processResources depends on.
        projectDir.resolve("build.gradle").appendText(
            "\n" + """
            def generateResources = tasks.register('generateResources') {
                def output = layout.buildDirectory.dir('generated-resources')
                outputs.dir(output)
                doLast {
                    def file = output.get().file('generated.properties').asFile
                    file.parentFile.mkdirs()
                    file.text = 'key=value'
                }
            }
            sourceSets.main.resources.srcDir(layout.buildDirectory.dir('generated-resources').get().asFile)
            tasks.named('processResources') { dependsOn(generateResources) }
            """.trimIndent() + "\n"
        )

        val result = runner("classes", "jmixLint", "--configuration-cache").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":generateResources")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, result.task(":jmixLint")?.outcome)
    }

    @Test
    fun `does not register the task without the java plugin`() {
        projectDir.resolve("build.gradle").writeText("plugins {\n    id 'io.jmix.lint'\n}\n")

        val result = runner("tasks", "--all").build()

        assertFalse(result.output.contains("jmixLint"))
    }

    /** A finding that needs no library: a menu file with a tag that isn't closed. */
    private companion object {
        /** The parser reports the column where it found the error. */
        val MALFORMED_MENU_FINDING = Regex("""src/main/resources/com/company/menu\.xml:3:\d+: WARNING \[JmixLintMalformedXml]""")
    }

    private fun writeMalformedMenu() {
        projectDir.resolve("src/main/resources/com/company/menu.xml").apply {
            parentFile.mkdirs()
            writeText("<menu-config>\n    <item id=\"customers\">\n</menu-config>\n")
        }
    }

    private fun runner(vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDir)
        .withPluginClasspath()
        .withArguments(*arguments, "--stacktrace")
        .forwardOutput()
}
