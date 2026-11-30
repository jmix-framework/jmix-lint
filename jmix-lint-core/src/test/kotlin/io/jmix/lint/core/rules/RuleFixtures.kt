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
import java.util.stream.Collectors

/**
 * Runs rules against the fixtures in `io.jmix.lint.fixtures.<package>`: classes (test sources, Java and
 * Kotlin) and resources (`src/test/resources`). Fixtures mark every line where a finding is expected with
 * `expect: <RuleId>` in a comment, several per line if needed. Where a comment can't share the line, as in
 * `.properties` files, `expect-next: <RuleId>` marks the next line. `expect-suppressed: <RuleId>` marks a
 * finding that a suppression marker in the source suppresses.
 */
object RuleFixtures {

    private val projectDir = Path.of(System.getProperty("jmixLint.projectDir"))
    private val classesDirs = paths("jmixLint.testClassesDirs")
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
    ): Pair<List<Finding>, List<Finding>> {
        val context = LintContext(projectDir, classesDirs, sourceDirs, resourceDirs, classpath + libraries, dbNameLengths = dbNameLengths)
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
        val (findings, suppressed) = runWithSuppressed(rule, fixturePackage, classesDirs, dbNameLengths, libraries)
        assertEquals(expected, findings.map { "${it.location?.file}:${it.location?.line}" }.sorted()) { findings.joinToString("\n") }
        assertEquals(expectedSuppressed, suppressed.map { "${it.location?.file}:${it.location?.line}" }.sorted()) {
            "Suppressed:\n" + suppressed.joinToString("\n")
        }
        return findings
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
     * methods named [removedMethod] and the fields named [removedField]: the classes as a Jmix version without
     * that method or enum constant has them.
     */
    fun copyClasses(packages: List<String>, targetDir: Path, removedMethod: String? = null, removedField: String? = null) {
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
                ctClass.declaredFields.filter { it.name == removedField }.forEach(ctClass::removeField)
                ctClass.writeFile(targetDir.toString())
            }
        }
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

    private fun packageDir(fixturePackage: String): String = "io/jmix/lint/fixtures/" + fixturePackage.replace('.', '/')

    private fun relative(file: Path): String = projectDir.relativize(file).toString().replace(File.separatorChar, '/')

    private fun paths(property: String): List<Path> =
        System.getProperty(property).split(File.pathSeparator).filter { it.isNotBlank() }.map { Path.of(it) }
}
