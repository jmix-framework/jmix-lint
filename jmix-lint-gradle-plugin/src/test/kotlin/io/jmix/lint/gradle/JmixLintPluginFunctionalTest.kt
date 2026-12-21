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
        writeMenuWithWarning()

        val first = runner("jmixLint", "--build-cache").build()
        val second = runner("jmixLint", "--build-cache").build()
        projectDir.resolve("build").deleteRecursively()
        val third = runner("jmixLint", "--build-cache").build()

        assertEquals(TaskOutcome.SUCCESS, first.task(":jmixLintAnalyze")?.outcome)
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(":jmixLintAnalyze")?.outcome)
        assertEquals(TaskOutcome.FROM_CACHE, third.task(":jmixLintAnalyze")?.outcome)
        for (result in listOf(first, second, third)) {
            assertEquals(TaskOutcome.SUCCESS, result.task(":jmixLint")?.outcome)
            assertTrue(MENU_WARNING.containsMatchIn(result.output)) { result.output }
            // A file:// URL, which IDE consoles link
            assertTrue(
                result.output.contains(
                    "0 errors, 1 warnings, 0 infos. Report: " +
                        projectDir.canonicalFile.resolve("build/reports/jmix-lint/jmix-lint.json").toPath().toUri() + "\n"
                )
            ) { result.output }
            // The finding's file as an absolute path, which they link too
            assertTrue(result.output.contains("\n" + projectDir.canonicalFile.resolve("src/main/resources/com/company/menu.xml").absolutePath + ":3:")) {
                result.output
            }
        }
    }

    @Test
    fun `a failing run fails again without repeating the analysis`() {
        writeMenuWithWarning()
        projectDir.resolve("build.gradle").appendText(
            "\njmixLint {\n    failOnSeverity = io.jmix.lint.core.Severity.WARNING\n}\n"
        )

        val first = runner("jmixLint").buildAndFail()
        val second = runner("jmixLint").buildAndFail()

        assertEquals(TaskOutcome.SUCCESS, first.task(":jmixLintAnalyze")?.outcome)
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(":jmixLintAnalyze")?.outcome)
        assertEquals(TaskOutcome.FAILED, second.task(":jmixLint")?.outcome)
        assertTrue(second.output.contains("[JmixMenuItemIcon]"))
        assertTrue(second.output.contains("Jmix Lint found 1 problem(s) with severity WARNING or higher"))
    }

    @Test
    fun `a quiet run names the report when findings reach failOnSeverity`() {
        writeMenuWithWarning()
        val report = projectDir.canonicalFile.resolve("build/reports/jmix-lint/jmix-lint.json").toPath().toUri()

        // -q hides the findings, but not the summary line with the report, which the failure doesn't name
        val failing = runner("jmixLint", "-q", "--fail-on-severity=WARNING").buildAndFail()
        assertTrue(failing.output.contains("0 errors, 1 warnings, 0 infos. Report: $report\n")) { failing.output }
        assertFalse(failing.output.contains("[JmixMenuItemIcon]")) { failing.output }
        // The same when the build doesn't fail, which -q would otherwise leave silent
        val ignored = runner("jmixLint", "-q", "--fail-on-severity=WARNING", "--ignore-failures").build()
        assertTrue(ignored.output.contains("Report: $report\n")) { ignored.output }
        // Below failOnSeverity a quiet run is quiet
        val passing = runner("jmixLint", "-q").build()
        assertFalse(passing.output.contains("Report: ")) { passing.output }
    }

    @Test
    fun `with ignoreFailures, warns about the problems that would fail the build and doesn't fail`() {
        writeMenuWithWarning()
        projectDir.resolve("build.gradle").appendText("\njmixLint {\n    ignoreFailures = true\n}\n")

        // The warning is below the default ERROR: nothing would fail the build
        val belowThreshold = runner("jmixLint").build()

        assertEquals(TaskOutcome.SUCCESS, belowThreshold.task(":jmixLint")?.outcome)
        assertFalse(belowThreshold.output.contains("not failing because ignoreFailures")) { belowThreshold.output }

        projectDir.resolve("build.gradle").appendText(
            "\njmixLint {\n    failOnSeverity = io.jmix.lint.core.Severity.WARNING\n}\n"
        )
        val ignored = runner("jmixLint").build()

        assertEquals(TaskOutcome.SUCCESS, ignored.task(":jmixLint")?.outcome)
        assertTrue(MENU_WARNING.containsMatchIn(ignored.output)) { ignored.output }
        assertTrue(
            ignored.output.contains(
                "Jmix Lint found 1 problem(s) with severity WARNING or higher; not failing because ignoreFailures = true"
            )
        ) { ignored.output }
    }

    @Test
    fun `Gradle properties set the failure settings for one run, before the extension`() {
        writeMenuWithWarning()

        // A warning fails only with WARNING, which the property gives in any case
        assertEquals(TaskOutcome.SUCCESS, runner("jmixLint").build().task(":jmixLint")?.outcome)
        val strict = runner("jmixLint", "-PjmixLint.failOnSeverity=warning").buildAndFail()
        assertTrue(strict.output.contains("Jmix Lint found 1 problem(s) with severity WARNING or higher")) { strict.output }

        projectDir.resolve("build.gradle").appendText(
            "\njmixLint {\n    failOnSeverity = io.jmix.lint.core.Severity.WARNING\n    ignoreFailures = true\n}\n"
        )
        val lenient = runner("jmixLint", "-PjmixLint.failOnSeverity=ERROR").build()
        assertFalse(lenient.output.contains("problem(s) with severity")) { lenient.output }
        val notIgnored = runner("jmixLint", "-PjmixLint.ignoreFailures=FALSE").buildAndFail()
        assertTrue(notIgnored.output.contains("Jmix Lint found 1 problem(s) with severity WARNING or higher")) {
            notIgnored.output
        }
    }

    @Test
    fun `the failure settings properties work with the configuration cache`() {
        writeMenuWithWarning()

        runner("jmixLint", "--configuration-cache", "-PjmixLint.failOnSeverity=ERROR").build()
        val strict = runner("jmixLint", "--configuration-cache", "-PjmixLint.failOnSeverity=WARNING").buildAndFail()
        val again = runner("jmixLint", "--configuration-cache", "-PjmixLint.failOnSeverity=WARNING").buildAndFail()

        assertTrue(strict.output.contains("Jmix Lint found 1 problem(s)")) { strict.output }
        assertTrue(again.output.contains("Reusing configuration cache.")) { again.output }
        assertTrue(again.output.contains("Jmix Lint found 1 problem(s)")) { again.output }
    }

    @Test
    fun `an invalid value of a failure settings property fails the build and names the valid ones`() {
        val severity = runner("jmixLint", "-PjmixLint.failOnSeverity=warn").buildAndFail()
        val ignore = runner("jmixLint", "-PjmixLint.ignoreFailures=yes").buildAndFail()

        assertTrue(
            severity.output.contains(
                "Invalid value 'warn' of the Gradle property jmixLint.failOnSeverity: use INFO, WARNING, ERROR"
            )
        ) { severity.output }
        assertTrue(
            ignore.output.contains("Invalid value 'yes' of the Gradle property jmixLint.ignoreFailures: use true or false")
        ) { ignore.output }
    }

    @Test
    fun `options set the failure settings for one run, before the Gradle properties and the extension`() {
        writeMenuWithWarning()

        val strict = runner("jmixLint", "--fail-on-severity=warning").buildAndFail()
        assertTrue(strict.output.contains("Jmix Lint found 1 problem(s) with severity WARNING or higher")) { strict.output }
        assertEquals(TaskOutcome.SUCCESS, runner("jmixLint", "-PjmixLint.failOnSeverity=WARNING", "--fail-on-severity=ERROR").build().task(":jmixLint")?.outcome)
        val invalid = runner("jmixLint", "--fail-on-severity=warn").buildAndFail()
        assertTrue(invalid.output.contains("warn")) { invalid.output }

        projectDir.resolve("build.gradle").appendText(
            "\njmixLint {\n    failOnSeverity = io.jmix.lint.core.Severity.WARNING\n    ignoreFailures = true\n}\n"
        )
        val notIgnored = runner("jmixLint", "--no-ignore-failures").buildAndFail()
        assertTrue(notIgnored.output.contains("Jmix Lint found 1 problem(s) with severity WARNING or higher")) { notIgnored.output }
        val ignored = runner("jmixLint", "-PjmixLint.ignoreFailures=false", "--ignore-failures").build()
        assertTrue(ignored.output.contains("not failing because ignoreFailures = true")) { ignored.output }

        val none = runner("jmixLint", "-PjmixLint.maxPrintedFindings=1", "--max-printed-findings=0").build()
        assertTrue(MENU_WARNING.containsMatchIn(none.output)) { none.output }
        val invalidCount = runner("jmixLint", "--max-printed-findings=all").buildAndFail()
        assertTrue(invalidCount.output.contains("Invalid value 'all' of --max-printed-findings: use a number, 0 for all")) {
            invalidCount.output
        }
    }

    @Test
    fun `help lists the options of jmixLint and of jmixLintBaseline`() {
        val lint = runner("help", "--task", "jmixLint").build().output
        val baseline = runner("help", "--task", "jmixLintBaseline").build().output

        for (option in listOf("--fail-on-severity", "--ignore-failures", "--no-ignore-failures", "--max-printed-findings", "--baseline")) {
            assertTrue(lint.contains(option)) { lint }
        }
        assertTrue(Regex("""Available values are:\s+ERROR\s+INFO\s+WARNING""").containsMatchIn(lint)) { lint }
        assertTrue(lint.contains("overrides the Gradle property jmixLint.failOnSeverity")) { lint }
        assertTrue(baseline.contains("--baseline")) { baseline }
        assertTrue(baseline.contains("The baseline file to write, relative to the module's directory")) { baseline }
    }

    @Test
    fun `a failure says how to describe a rule and where the options are`() {
        writeMenuWithWarning()

        val failure = runner("jmixLint", "--fail-on-severity=WARNING").buildAndFail()
        val ignored = runner("jmixLint", "--fail-on-severity=WARNING", "--ignore-failures").build()

        val more = "About a rule: ./gradlew :jmixLintRules --rule <id>. Options of this task: ./gradlew help --task :jmixLint"
        assertTrue(failure.output.contains(more)) { failure.output }
        assertTrue(ignored.output.contains(more)) { ignored.output }
        assertFalse(runner("jmixLint").build().output.contains("About a rule")) { "Printed without a failure" }
    }

    @Test
    fun `jmixLintRules lists the rules and describes one`() {
        projectDir.resolve("build.gradle").appendText("\njmixLint {\n    disabledRules = ['JmixEntityIdMissing']\n}\n")

        val list = runner("jmixLintRules", "-q", "--configuration-cache").build().output

        assertTrue(list.contains("Jmix Lint ")) { list }
        assertTrue(Regex("""^ERROR\s+JmixMenuItemIcon\s+\S""", RegexOption.MULTILINE).containsMatchIn(list)) { list }
        assertTrue(Regex("""^INFO\s+JmixRedundantAnnotation\s""", RegexOption.MULTILINE).containsMatchIn(list)) { list }
        assertTrue(Regex("""JmixEntityIdMissing\s+.+ \(disabled in this project\)""").containsMatchIn(list)) { list }
        assertTrue(list.contains("To describe a rule: ./gradlew :jmixLintRules --rule <id>")) { list }
        assertEquals(
            Regex("""^(ERROR|WARNING|INFO) +\w+  """, RegexOption.MULTILINE).findAll(list).count(),
            Regex("""(\d+) rules""").find(list)!!.groupValues[1].toInt(),
        )

        val rule = runner("jmixLintRules", "--rule", "JmixMenuItemIcon", "-q").build().output
        assertTrue(rule.contains("JmixMenuItemIcon: ")) { rule }
        assertTrue(rule.contains("Severity: ERROR at most.")) { rule }
        assertTrue(runner("jmixLintRules", "--rule=JmixEntityIdMissing", "-q").build().output.contains("Disabled in this project"))

        val unknown = runner("jmixLintRules", "--rule=JmixMenuItemIcn").buildAndFail().output
        assertTrue(unknown.contains("Unknown Jmix Lint rule 'JmixMenuItemIcn'. Did you mean `JmixMenuItemIcon`?")) { unknown }
    }

    @Test
    fun `prints at most maxPrintedFindings findings, then how many more there are`() {
        repeat(52) { index ->
            projectDir.resolve("src/main/resources/com/company/menu-$index.xml").apply {
                parentFile.mkdirs()
                writeText("<menu-config xmlns=\"http://jmix.io/schema/flowui/menu\">\n    <item id=\"customers\">\n        <icon><svgIcon icon=\"\"/></icon>\n    </item>\n</menu-config>\n")
            }
        }
        fun printed(result: org.gradle.testkit.runner.BuildResult) = Regex("""\[JmixMenuItemIcon]""").findAll(result.output).count()

        val capped = runner("jmixLint").build()

        assertEquals(50, printed(capped)) { capped.output }
        assertTrue(
            capped.output.contains("Jmix Lint: 2 more findings not printed (maxPrintedFindings = 50): 2 warnings.\n")
        ) { capped.output }
        assertTrue(capped.output.contains("0 errors, 52 warnings, 0 infos")) { capped.output }
        val json = projectDir.resolve("build/reports/jmix-lint/jmix-lint.json").readText()
        assertEquals(52, Regex(""""ruleId": "JmixMenuItemIcon"""").findAll(json).count())

        val all = runner("jmixLint", "-PjmixLint.maxPrintedFindings=0").build()
        assertEquals(52, printed(all))
        assertFalse(all.output.contains("more findings not printed")) { all.output }

        projectDir.resolve("build.gradle").appendText("\njmixLint {\n    maxPrintedFindings = 3\n}\n")
        assertEquals(3, printed(runner("jmixLint").build()))
        assertEquals(1, printed(runner("jmixLint", "-PjmixLint.maxPrintedFindings=1").build()))
    }

    @Test
    fun `an invalid maxPrintedFindings property fails the build`() {
        val negative = runner("jmixLint", "-PjmixLint.maxPrintedFindings=-1").buildAndFail()
        val text = runner("jmixLint", "-PjmixLint.maxPrintedFindings=all").buildAndFail()

        assertTrue(
            negative.output.contains("Invalid value '-1' of the Gradle property jmixLint.maxPrintedFindings: use a number, 0 for all")
        ) { negative.output }
        assertTrue(text.output.contains("Invalid value 'all' of the Gradle property jmixLint.maxPrintedFindings")) { text.output }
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
    fun `compares the module with the modules of the build it depends on`() {
        val jakartaPersistence = System.getProperty("jmixLint.jakartaPersistenceVersion")
        projectDir.resolve("settings.gradle").writeText("rootProject.name = 'sample'\ninclude 'core', 'app'\n")
        projectDir.resolve("build.gradle").writeText("")
        fun module(name: String, plugin: String, dependencies: String) =
            projectDir.resolve("$name/build.gradle").apply {
                parentFile.mkdirs()
                writeText(
                    """
                    plugins {
                        id '$plugin'
                        id 'io.jmix.lint'
                    }

                    repositories { mavenCentral() }
                    dependencies {
                        $dependencies
                    }
                    """.trimIndent()
                )
            }
        module("core", "java-library", "api 'jakarta.persistence:jakarta.persistence-api:$jakartaPersistence'")
        module("app", "java", "implementation project(':core')")
        projectDir.resolve("core/src/main/java/io/jmix/core/metamodel/annotation/JmixEntity.java").apply {
            parentFile.mkdirs()
            writeText(
                "package io.jmix.core.metamodel.annotation;\n\n" +
                    "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\n" +
                    "public @interface JmixEntity {\n}\n"
            )
        }
        fun entity(module: String, name: String) =
            projectDir.resolve("$module/src/main/java/com/company/$module/$name.java").apply {
                parentFile.mkdirs()
                writeText(
                    """
                    package com.company.$module;

                    import io.jmix.core.metamodel.annotation.JmixEntity;
                    import jakarta.persistence.Entity;
                    import jakarta.persistence.Id;
                    import jakarta.persistence.Table;

                    @JmixEntity
                    @Entity
                    @Table(name = "ORDERS")
                    public class $name {
                        @Id
                        private Long id;
                    }
                    """.trimIndent()
                )
            }
        entity("core", "Order")
        entity("app", "Purchase")

        val result = runner("jmixLint", "--configuration-cache").build()

        // The table of the core module's entity, a project dependency of app; core doesn't see app's
        assertTrue(
            result.output.contains(
                "app/src/main/java/com/company/app/Purchase.java:10:15: WARNING [JmixUniqueTableName] Entity with the " +
                    "same table name already exists"
            )
        ) { result.output }
        assertFalse(result.output.contains("core/src/main/java/com/company/core/Order.java:10:15")) { result.output }
    }

    @Test
    fun `reads the menus and application classes of the modules of the build it depends on`() {
        val jakartaPersistence = System.getProperty("jmixLint.jakartaPersistenceVersion")
        projectDir.resolve("settings.gradle").writeText("rootProject.name = 'sample'\ninclude 'web', 'app'\n")
        projectDir.resolve("build.gradle").writeText("")
        // Groovy stands in for Kotlin: a module with two class directories, without a plugin to download
        projectDir.resolve("web/build.gradle").apply {
            parentFile.mkdirs()
            writeText(
                """
                plugins {
                    id 'groovy'
                    id 'java-library'
                    id 'io.jmix.lint'
                }

                repositories { mavenCentral() }
                dependencies {
                    implementation localGroovy()
                    api 'jakarta.persistence:jakarta.persistence-api:$jakartaPersistence'
                }
                """.trimIndent()
            )
        }
        projectDir.resolve("app/build.gradle").apply {
            parentFile.mkdirs()
            writeText(
                """
                plugins {
                    id 'java'
                    id 'io.jmix.lint'
                }

                repositories { mavenCentral() }
                dependencies { implementation project(':web') }
                """.trimIndent()
            )
        }
        fun source(path: String, text: String) = projectDir.resolve(path).apply {
            parentFile.mkdirs()
            writeText(text.trimIndent() + "\n")
        }
        fun stub(name: String, target: String, members: String = "") {
            val packageName = name.substringBeforeLast('.')
            source(
                "web/src/main/java/${name.replace('.', '/')}.java",
                """
                package $packageName;

                @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
                @java.lang.annotation.Target(java.lang.annotation.ElementType.$target)
                public @interface ${name.substringAfterLast('.')} {
                    $members
                }
                """,
            )
        }
        stub("io.jmix.core.metamodel.annotation.JmixEntity", "TYPE")
        stub("io.jmix.core.entity.annotation.ReplaceEntity", "TYPE", "Class<?> value();")
        stub("io.jmix.security.role.annotation.ResourceRole", "TYPE", "String name(); String code();")
        stub("io.jmix.securityflowui.role.annotation.MenuPolicy", "METHOD", "String[] menuIds();")
        stub("org.springframework.boot.autoconfigure.SpringBootApplication", "TYPE")
        source(
            "web/src/main/groovy/com/company/web/WebApplication.groovy",
            """
            package com.company.web

            import org.springframework.boot.autoconfigure.SpringBootApplication

            @SpringBootApplication
            class WebApplication {
            }
            """,
        )
        source(
            "web/src/main/java/com/company/web/WebCustomer.java",
            """
            package com.company.web;

            import io.jmix.core.metamodel.annotation.JmixEntity;
            import jakarta.persistence.Entity;
            import jakarta.persistence.Id;

            @JmixEntity
            @Entity
            public class WebCustomer {
                @Id
                private Long id;
            }
            """,
        )
        source("web/src/main/resources/com/company/web/module.properties", "jmix.ui.menu-config = com/company/web/menu.xml")
        source(
            "web/src/main/resources/com/company/web/menu.xml",
            """
            <menu-config xmlns="http://jmix.io/schema/flowui/menu">
                <menu id="webMenu" title="Web">
                    <item id="webItem" bean="webBean" beanMethod="run" title="Run"/>
                </menu>
            </menu-config>
            """,
        )
        source(
            "app/src/main/java/com/company/app/AppRole.java",
            """
            package com.company.app;

            import io.jmix.security.role.annotation.ResourceRole;
            import io.jmix.securityflowui.role.annotation.MenuPolicy;

            @ResourceRole(name = "App", code = "app")
            public interface AppRole {
                @MenuPolicy(menuIds = {"webMenu", "webItem", "missingItem"})
                void menus();
            }
            """,
        )
        source(
            "app/src/main/java/com/company/app/AppCustomer.java",
            """
            package com.company.app;

            import com.company.web.WebCustomer;
            import io.jmix.core.entity.annotation.ReplaceEntity;
            import io.jmix.core.metamodel.annotation.JmixEntity;
            import jakarta.persistence.Entity;

            @JmixEntity
            @Entity
            @ReplaceEntity(WebCustomer.class)
            public class AppCustomer extends WebCustomer {
            }
            """,
        )

        val result = runner(":app:jmixLint", "--configuration-cache").build()

        // The menu of web is in its resources, not on app's compile classpath
        assertTrue(
            result.output.contains("[JmixDesignTimeRoleAbsentScreenInspection] Menu item missingItem does not exist.")
        ) { result.output }
        assertFalse(result.output.contains("Menu item webMenu does not exist.")) { result.output }
        assertFalse(result.output.contains("Menu item webItem does not exist.")) { result.output }
        // web's application class is in its Groovy class directory, the entity in its Java one
        assertTrue(
            result.output.contains(
                "app/src/main/java/com/company/app/AppCustomer.java:10:1: WARNING [JmixReplaceEntityInSameProject] " +
                    "Entity should not replace an entity from the same project"
            )
        ) { result.output }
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
                    @jakarta.persistence.Id
                    private Long id;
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
    fun `prints and reports the hint of a finding`() {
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
                import jakarta.persistence.*;

                @JmixEntity
                @Entity
                @Table(name = "CUSTOMER", indexes = @Index(name = "IDX_CUSTOMER_NAME", columnList = "NAEM"))
                public class Customer {
                    @Id
                    @Column(name = "ID")
                    private Long id;

                    @Column(name = "NAME")
                    private String name;
                }
                """.trimIndent()
            )
        }

        val result = runner("jmixLint").build()

        val hint = "Did you mean `NAME`? Valid columns of the table: `ID`, `NAME`."
        // The console leaves out the backticks that mark code; the reports keep them
        val printedHint = hint.replace("`", "")
        assertTrue(result.output.contains("[JmixIndexOfMissingColumn] Index points to a non-existent column: NAEM\n    Hint: $printedHint")) {
            result.output
        }
        val json = projectDir.resolve("build/reports/jmix-lint/jmix-lint.json").readText()
        assertTrue(json.contains("\"hint\": \"$hint\"")) { json }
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

        // EclipseLink can't start without the id: an error, which fails the build by default
        val errors = runner("jmixLint").buildAndFail()

        assertTrue(
            errors.output.contains(
                "src/main/java/com/company/entity/Customer.java:9:14: ERROR [JmixEntityIdMissing] Entity has no id attribute"
            )
        ) { errors.output }
        assertTrue(errors.output.contains("Jmix Lint found 1 problem(s) with severity ERROR or higher")) { errors.output }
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
                    <menu id="customers"/>
                    <menu id="customers"/>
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
    fun `does not register the module tasks without the java plugin, nor jmixLintAll in a single project`() {
        projectDir.resolve("build.gradle").writeText("plugins {\n    id 'io.jmix.lint'\n}\n")

        val result = runner("tasks", "--all").build()

        assertFalse(Regex("""^jmixLint(Analyze|Baseline)? """, RegexOption.MULTILINE).containsMatchIn(result.output)) { result.output }
        // Every project that applies the plugin can describe the rules
        assertTrue(result.output.contains("jmixLintRules - Lists the Jmix Lint rules")) { result.output }
        assertFalse(result.output.contains("jmixLintAll")) { result.output }
        assertFalse(result.output.contains("jmixLintBaselineAll")) { result.output }
        // Hidden, for a composite that includes this build
        assertTrue(result.output.contains("jmixLintAnalyzeBuild")) { result.output }
    }

    @Test
    fun `jmixLintAll and jmixLintBaselineAll are not found in a single project`() {
        // Gradle takes a name that isn't found for an abbreviation: no task of the root may match these
        for (task in listOf("jmixLintAll", "jmixLintBaselineAll")) {
            val result = runner(task).buildAndFail()

            assertTrue(result.output.contains("Task '$task' not found in root project 'sample'")) { result.output }
        }
    }

    /** A warning that needs no library: a menu item with an empty icon. */
    private companion object {
        /** The parser reports the column where it found the error. */
        val MENU_WARNING = Regex("""src/main/resources/com/company/menu\.xml:3:\d+: WARNING \[JmixMenuItemIcon]""")
    }

    private fun writeMenuWithWarning() {
        projectDir.resolve("src/main/resources/com/company/menu.xml").apply {
            parentFile.mkdirs()
            writeText("<menu-config xmlns=\"http://jmix.io/schema/flowui/menu\">\n    <item id=\"customers\">\n        <icon><svgIcon icon=\"\"/></icon>\n    </item>\n</menu-config>\n")
        }
    }

    private fun runner(vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDir)
        .withPluginClasspath()
        .withArguments(*arguments, "--stacktrace")
        .forwardOutput()
}
