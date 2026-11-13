package io.jmix.lint.core.source

import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.bytecode.MemberInfo
import io.jmix.lint.core.bytecode.MethodInfo
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors

/**
 * Finds where classes and members found in bytecode are declared in source files.
 *
 * Bytecode only names the source file and has line numbers for method bodies, so declarations are
 * found with simple patterns. A line that can't be found is reported as `null`; the file still helps.
 */
class SourceLocator(private val sourceDirs: List<Path>) {

    private val filesByName: Map<String, List<Path>> by lazy {
        sourceDirs.filter { Files.isDirectory(it) }
            .flatMap { dir ->
                Files.walk(dir).use { paths ->
                    paths.filter { Files.isRegularFile(it) && isSourceFile(it) }.collect(Collectors.toList())
                }
            }
            .groupBy { it.fileName.toString() }
    }

    private val linesCache = HashMap<Path, List<String>>()

    fun sourceFile(classInfo: ClassInfo): Path? {
        val fileName = classInfo.sourceFileName ?: return null
        val packagePath = classInfo.packageName.replace('.', '/')
        sourceDirs.map { it.resolve(packagePath).resolve(fileName) }
            .firstOrNull { Files.isRegularFile(it) }
            ?.let { return it }
        // Kotlin files don't have to live in their package's directory.
        val candidates = filesByName[fileName].orEmpty()
        return candidates.singleOrNull()
            ?: candidates.firstOrNull { file -> classLine(lines(file), classInfo) != null }
    }

    fun line(classInfo: ClassInfo): Int? {
        val file = sourceFile(classInfo) ?: return null
        return classLine(lines(file), classInfo)
    }

    fun line(member: MemberInfo): Int? =
        declarationLine(member) ?: (member as? MethodInfo)?.takeIf { sourceFile(it.declaringClass) != null }?.firstLine

    /**
     * True if the member is declared in its class's source file. Used to tell a method written in the
     * source from one that entity enhancement added to an enhanced class.
     */
    fun declares(member: MemberInfo): Boolean = declarationLine(member) != null

    fun lineCount(file: Path): Int = lines(file).size

    /** The first line of [file] that contains [text]. */
    fun lineContaining(file: Path, text: String): Int? =
        lines(file).indexOfFirst { text in it }.takeIf { it >= 0 }?.plus(1)

    private fun declarationLine(member: MemberInfo): Int? {
        val file = sourceFile(member.declaringClass) ?: return null
        val lines = lines(file)
        val from = classLine(lines, member.declaringClass) ?: 1
        val pattern = when (member) {
            is FieldInfo -> fieldPattern(member, isKotlin(file))
            is MethodInfo -> methodPattern(member, isKotlin(file))
        }
        return findLine(lines, pattern, from)
    }

    private fun classLine(lines: List<String>, classInfo: ClassInfo): Int? {
        val name = Regex.escape(classInfo.simpleName)
        return findLine(lines, Regex("""\b(class|interface|enum|object|record)\s+$name\b"""), 1)
    }

    private fun fieldPattern(field: FieldInfo, kotlin: Boolean): Regex {
        val name = Regex.escape(field.name)
        if (kotlin) return Regex("""\b(val|var)\s+$name\b""")
        val type = Regex.escape(field.typeName.substringBefore('[').substringAfterLast('.').substringAfterLast('$'))
        return Regex("""^(?!\s*(return|throw|else)\b).*\b$type\s*(<.*>)?\s*(\[\s*])*\s+$name\s*[=;,]""")
    }

    private fun methodPattern(method: MethodInfo, kotlin: Boolean): Regex {
        val name = Regex.escape(method.name)
        if (kotlin) return Regex("""\bfun\s+(<[^>]*>\s*)?([\w.]+\.)?$name\s*\(""")
        return Regex("""^(?!\s*(return|throw|new|else)\b)\s*[\w@$.<>\[\],?\s]*[\w>\]]\s+$name\s*\(""")
    }

    private fun findLine(lines: List<String>, pattern: Regex, from: Int): Int? {
        for (index in (from - 1).coerceAtLeast(0) until lines.size) {
            if (pattern.containsMatchIn(lines[index])) return index + 1
        }
        return null
    }

    private fun lines(file: Path): List<String> =
        linesCache.getOrPut(file) { Files.readAllLines(file, StandardCharsets.UTF_8) }

    private companion object {
        fun isSourceFile(path: Path): Boolean = path.fileName.toString().let { it.endsWith(".java") || it.endsWith(".kt") }

        fun isKotlin(path: Path): Boolean = path.fileName.toString().endsWith(".kt")
    }
}
