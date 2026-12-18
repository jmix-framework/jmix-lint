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

package io.jmix.lint.core.rules

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.LintEngine
import io.jmix.lint.core.Rule
import javassist.ClassPool
import javassist.CtField
import javassist.CtNewMethod
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.stream.Collectors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Runs rules against the fixtures in `io.jmix.lint.fixtures.<package>`: classes (test sources, Java and
 * Kotlin) and resources (`src/test/resources`). Fixtures mark every line where a finding is expected with
 * `expect: <RuleId>` in a comment, several per line if needed. Where a comment can't share the line, as in
 * `.properties` files, `expect-next: <RuleId>` marks the next line. `expect-suppressed: <RuleId>` marks a
 * finding that a suppression marker in the source suppresses.
 */
object RuleFixtures {

    private val projectDir = Path.of(System.getProperty("jmixLint.projectDir"))
    /** The directories of the compiled test sources: the fixtures and the stubs. */
    val classesDirs = paths("jmixLint.testClassesDirs")
    private val sourceDirs = paths("jmixLint.testSourceDirs")
    private val resourceDirs = paths("jmixLint.testResourceDirs")

    /** Libraries the fixtures use, as the plugin passes the compile classpath. */
    private val classpath = listOf(
        jakarta.persistence.Entity::class.java,
        jakarta.validation.constraints.NotNull::class.java,
        Unit::class.java,
    ).map { Path.of(it.protectionDomain.codeSource.location.toURI()) }.distinct()
    private val marker = Regex("""(?<![\w-])expect(-next)?: (\w+)""")
    private val suppressedMarker = Regex("""(?<![\w-])expect-suppressed(-next)?: (\w+)""")

    /** Findings of [rule] for classes in the fixture package. */
    fun run(
        rule: Rule,
        fixturePackage: String,
        classesDirs: List<Path> = this.classesDirs,
        dbNameLengths: Map<String, Int> = emptyMap(),
        libraries: List<Path> = emptyList(),
    ): List<Finding> = runWithSuppressed(rule, fixturePackage, classesDirs, dbNameLengths, libraries).first

    /** Reported and suppressed findings of [rule] for classes in the fixture package. */
    private fun runWithSuppressed(
        rule: Rule,
        fixturePackage: String,
        classesDirs: List<Path>,
        dbNameLengths: Map<String, Int>,
        libraries: List<Path>,
    ): Pair<List<Finding>, List<Finding>> =
        runWithSuppressed(rule, fixturePackage, LintContext(projectDir, classesDirs, sourceDirs, resourceDirs, classpath + libraries, dbNameLengths = dbNameLengths))

    private fun runWithSuppressed(rule: Rule, fixturePackage: String, context: LintContext): Pair<List<Finding>, List<Finding>> {
        val result = LintEngine(listOf(rule)).run(context)
        assertTrue(result.ruleFailures.isEmpty()) { "Rule failed: ${result.ruleFailures}" }
        val prefix = "io.jmix.lint.fixtures.$fixturePackage."
        val directory = "/${packageDir(fixturePackage)}/"
        val inPackage = { finding: Finding ->
            finding.target?.startsWith(prefix) == true || finding.location?.file?.contains(directory) == true
        }
        return result.findings.filter(inPackage) to result.suppressed.map { it.finding }.filter(inPackage)
    }

    /**
     * Checks that [rule] reports exactly the lines marked with `// expect: <RuleId>`, and suppresses exactly
     * those marked with `// expect-suppressed: <RuleId>`, once each. [libraries] are added to the classpath.
     */
    fun assertMatchesExpectations(
        rule: Rule,
        fixturePackage: String,
        classesDirs: List<Path> = this.classesDirs,
        dbNameLengths: Map<String, Int> = emptyMap(),
        libraries: List<Path> = emptyList(),
    ): List<Finding> {
        val expected = expected(marker, rule.info.id, fixturePackage)
        val expectedSuppressed = expected(suppressedMarker, rule.info.id, fixturePackage)
        assertTrue(expected.isNotEmpty() || expectedSuppressed.isNotEmpty()) {
            "No '// expect: ${rule.info.id}' markers in fixture package $fixturePackage"
        }
        return assertMatches(expected, expectedSuppressed, runWithSuppressed(rule, fixturePackage, classesDirs, dbNameLengths, libraries))
    }

    /**
     * Like [assertMatchesExpectations], with the classes of [fixturePackage] alone as the module. Its compile
     * classpath holds the classes of each of [projectPackages] in a class directory, as other modules of the build,
     * the classes of [libraryPackages] in one jar, as an add-on, and the test stubs of the Jmix, Vaadin and Spring
     * types, outside the fixture packages, in a directory of their own. The files are written to [tempDir];
     * [libraryFiles], by path, are added to the jar, such as the add-on's `module.properties`.
     */
    fun assertMatchesExpectationsOnClasspath(
        rule: Rule,
        fixturePackage: String,
        projectPackages: List<String>,
        libraryPackages: List<String>,
        tempDir: Path,
        libraryFiles: Map<String, String> = emptyMap(),
    ): List<Finding> {
        val stubs = tempDir.resolve("stubs")
        for (dir in classesDirs) {
            Files.walk(dir).use { paths -> paths.filter { Files.isRegularFile(it) }.collect(Collectors.toList()) }
                .filter { !dir.relativize(it).toString().replace(File.separatorChar, '/').startsWith(FIXTURES_DIR) }
                .forEach { copy(it, stubs.resolve(dir.relativize(it).toString())) }
        }
        val module = tempDir.resolve("module").also { copyPackage(fixturePackage, it) }
        val projectDirs = projectPackages.map { name -> tempDir.resolve("project-$name").also { copyPackage(name, it) } }
        val library = tempDir.resolve("library.jar")
        val libraryDir = tempDir.resolve("library").also { dir -> libraryPackages.forEach { copyPackage(it, dir) } }
        ZipOutputStream(Files.newOutputStream(library)).use { zip ->
            Files.walk(libraryDir).use { paths -> paths.filter { Files.isRegularFile(it) }.sorted().collect(Collectors.toList()) }.forEach { file ->
                zip.putNextEntry(ZipEntry(libraryDir.relativize(file).toString().replace(File.separatorChar, '/')))
                Files.copy(file, zip)
                zip.closeEntry()
            }
            libraryFiles.forEach { (path, text) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        val context = LintContext(
            // listOf: a Path is an Iterable of its name elements
            projectDir, listOf(module), sourceDirs, resourceDirs, classpath + listOf(stubs) + projectDirs + listOf(library),
            projectClasspath = projectDirs,
        )
        val expected = expected(marker, rule.info.id, fixturePackage)
        assertTrue(expected.isNotEmpty()) { "No '// expect: ${rule.info.id}' markers in fixture package $fixturePackage" }
        return assertMatches(expected, emptyList(), runWithSuppressed(rule, fixturePackage, context))
    }

    private fun assertMatches(expected: List<String>, expectedSuppressed: List<String>, result: Pair<List<Finding>, List<Finding>>): List<Finding> {
        val (findings, suppressed) = result
        assertEquals(expected, findings.map { "${it.location?.file}:${it.location?.line}" }.sorted()) { findings.joinToString("\n") }
        assertEquals(expectedSuppressed, suppressed.map { "${it.location?.file}:${it.location?.line}" }.sorted()) {
            "Suppressed:\n" + suppressed.joinToString("\n")
        }
        return findings
    }

    /** Copies the compiled classes of the fixture package [name], not of its subpackages, to [targetDir]. */
    private fun copyPackage(name: String, targetDir: Path) {
        val packagePath = packageDir(name)
        for (dir in classesDirs) {
            val source = dir.resolve(packagePath).takeIf { Files.isDirectory(it) } ?: continue
            Files.list(source).use { files -> files.filter { Files.isRegularFile(it) }.collect(Collectors.toList()) }
                .forEach { copy(it, targetDir.resolve(packagePath).resolve(it.fileName.toString())) }
        }
    }

    private fun copy(source: Path, target: Path) {
        Files.createDirectories(target.parent)
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING)
    }

    /**
     * Writes an enhanced copy of the compiled class to [targetDir], the way the Jmix and EclipseLink
     * enhancers change entities: marker interfaces, generated fields and generated methods. Like the Jmix
     * enhancer, it adds `hashCode()` and `toString()` only if the class doesn't declare them.
     */
    fun enhance(className: String, targetDir: Path) {
        val pool = ClassPool(true)
        classesDirs.forEach { pool.insertClassPath(it.toString()) }
        val ctClass = pool.get(className)
        ctClass.addInterface(pool.makeInterface("io.jmix.core.entity.JmixEntityEntryEnhanced"))
        ctClass.addInterface(pool.makeInterface("org.eclipse.persistence.internal.weaving.PersistenceWeaved"))
        ctClass.addField(CtField.make("protected Object _persistence_session;", ctClass))
        ctClass.addField(CtField.make("private Object _jmixEntityEntry;", ctClass))
        ctClass.addMethod(CtNewMethod.make("public Object __getEntityEntry() { return _jmixEntityEntry; }", ctClass))
        val declared = ctClass.declaredMethods.map { it.name }
        if ("hashCode" !in declared) {
            ctClass.addMethod(CtNewMethod.make("public int hashCode() { return 1; }", ctClass))
        }
        if ("toString" !in declared) {
            ctClass.addMethod(CtNewMethod.make("public String toString() { return \"enhanced\"; }", ctClass))
        }
        ctClass.writeFile(targetDir.toString())
    }

    /**
     * Copies the compiled classes of [packages] (not of their subpackages) to [targetDir], leaving out the
     * methods named [removedMethod] and the fields named [removedField] or in [removedFields]: the classes as a Jmix
     * version without that method or those enum constants has them.
     */
    fun copyClasses(
        packages: List<String>,
        targetDir: Path,
        removedMethod: String? = null,
        removedField: String? = null,
        removedFields: Set<String> = setOfNotNull(removedField),
    ) {
        val pool = ClassPool(true)
        classesDirs.forEach { pool.insertClassPath(it.toString()) }
        for (packageName in packages) {
            val classNames = classesDirs.map { it.resolve(packageName.replace('.', '/')) }
                .filter { Files.isDirectory(it) }
                .flatMap { dir -> Files.list(dir).use { files -> files.collect(Collectors.toList()) } }
                .map { it.fileName.toString() }
                .filter { it.endsWith(".class") }
                .map { "$packageName.${it.removeSuffix(".class")}" }
            for (className in classNames) {
                val ctClass = pool.get(className)
                ctClass.declaredMethods.filter { it.name == removedMethod }.forEach(ctClass::removeMethod)
                ctClass.declaredFields.filter { it.name in removedFields }.forEach(ctClass::removeField)
                ctClass.writeFile(targetDir.toString())
            }
        }
    }

    /**
     * Copies the compiled test classes, the fixtures and the stubs, to [targetDir], but those named in
     * [removedClasses]: the classes as a Jmix version without them has them. Returns the directories to run with.
     */
    fun copyClassesWithout(removedClasses: Set<String>, targetDir: Path): List<Path> {
        val removed = removedClasses.map { it.replace('.', '/') + ".class" }.toSet()
        for (dir in classesDirs.filter { Files.isDirectory(it) }) {
            Files.walk(dir).use { paths ->
                paths.filter { Files.isRegularFile(it) }.forEach { file ->
                    val relative = dir.relativize(file).joinToString("/")
                    if (relative !in removed) {
                        val target = targetDir.resolve(relative)
                        Files.createDirectories(target.parent)
                        Files.copy(file, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                    }
                }
            }
        }
        return listOf(targetDir)
    }

    /** Writes an empty public class named [className] to [targetDir], replacing a copied one. */
    fun writeEmptyClass(className: String, targetDir: Path) {
        ClassPool(true).makeClass(className).writeFile(targetDir.toString())
    }

    private fun expected(marker: Regex, ruleId: String, fixturePackage: String): List<String> =
        (sourceDirs + resourceDirs).map { it.resolve(packageDir(fixturePackage)) }
            .filter { Files.isDirectory(it) }
            .flatMap { dir -> Files.walk(dir).use { paths -> paths.filter { Files.isRegularFile(it) }.collect(Collectors.toList()) } }
            .flatMap { file ->
                Files.readAllLines(file).flatMapIndexed { index, line ->
                    marker.findAll(line).filter { it.groupValues[2] == ruleId }.map { match ->
                        val lineNumber = if (match.groupValues[1].isEmpty()) index + 1 else index + 2
                        "${relative(file)}:$lineNumber"
                    }.toList()
                }
            }
            .sorted()

    private fun packageDir(fixturePackage: String): String = FIXTURES_DIR + fixturePackage.replace('.', '/')

    private const val FIXTURES_DIR = "io/jmix/lint/fixtures/"

    private fun relative(file: Path): String = projectDir.relativize(file).toString().replace(File.separatorChar, '/')

    private fun paths(property: String): List<Path> =
        System.getProperty(property).split(File.pathSeparator).filter { it.isNotBlank() }.map { Path.of(it) }
}
