package io.jmix.lint.core

import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.FieldStore
import io.jmix.lint.core.bytecode.Instruction
import io.jmix.lint.core.bytecode.MemberInfo
import io.jmix.lint.core.bytecode.MethodCall
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.bytecode.ObjectCreation
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.bytecode.ValueSource
import io.jmix.lint.core.resource.ProjectResources
import io.jmix.lint.core.resource.ResourceFile
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.source.SourceLocator
import java.io.File
import java.nio.file.Path

/**
 * Everything rules may read about one module.
 *
 * [classesDirs] hold the module's own classes as compiled, before entity enhancement.
 * [classpath] holds dependencies, including other modules; entity classes there are already enhanced.
 *
 * @property module Gradle path of the module, e.g. `:core`; `:` for the root project
 * @property moduleDir the module's directory relative to the root project, with `/` separators;
 * empty for the root project
 */
class LintContext(
    val projectDir: Path,
    val classesDirs: List<Path>,
    val sourceDirs: List<Path> = emptyList(),
    val resourceDirs: List<Path> = emptyList(),
    val classpath: List<Path> = emptyList(),
    val module: String = ":",
    val moduleDir: String = "",
    /** The longest table, index and column names per data store; see [dbNameLengthLimit]. */
    val dbNameLengths: Map<String, Int> = emptyMap(),
) {
    /**
     * The longest table, index and column name the database of [dataStore] accepts, from
     * `jmixLint { dbNameLengths }`; null if there is no limit (a value of 0 or less). A data store that
     * isn't set gets [DEFAULT_DB_NAME_LENGTH], as in Studio.
     */
    fun dbNameLengthLimit(dataStore: String): Int? = (dbNameLengths[dataStore] ?: DEFAULT_DB_NAME_LENGTH).takeIf { it > 0 }

    /** Created on first use; one per run. */
    val classes: ProjectClasses by lazy { ProjectClasses(classesDirs, classpath) }

    val sources: SourceLocator by lazy { SourceLocator(sourceDirs) }

    /** Created on first use; one per run. */
    val resources: ProjectResources by lazy { ProjectResources(resourceDirs) }

    /** Where the class is declared; null if its source file isn't in this module. */
    fun locate(classInfo: ClassInfo): Location? {
        val file = sources.sourceFile(classInfo) ?: return null
        val declaration = sources.declaration(classInfo)
        return Location(relativePath(file), declaration?.line, declaration?.column)
    }

    /**
     * Where the field or method is declared; null if its source file isn't in this module. A method that
     * isn't found in the source, such as one a compiler generated, gets the first line of its body.
     */
    fun locate(member: MemberInfo): Location? {
        val file = sources.sourceFile(member.declaringClass) ?: return null
        val declaration = sources.declaration(member)
        if (declaration != null) return Location(relativePath(file), declaration.line, declaration.column)
        val line = (member as? MethodInfo)?.firstLine?.takeIf { it in 1..sources.lineCount(file) }
        return Location(relativePath(file), line)
    }

    /**
     * The annotation of type [typeName] on the field or method in its source file; the member itself if
     * the annotation isn't found there.
     */
    fun locateAnnotation(member: MemberInfo, typeName: String): Location? {
        val location = locate(member) ?: return null
        val outline = sources.sourceFile(member.declaringClass)?.let(sources::outline) ?: return location
        val annotation = sources.declaration(member)?.annotations?.firstOrNull { outline.refersTo(it, typeName) }
            ?: return location
        return location.copy(line = annotation.line, column = annotation.column)
    }

    /**
     * Where the instruction is; null if the class's source file isn't in this module. The column is that
     * of the called method's or created class's name, if it is on the line.
     */
    fun locate(instruction: Instruction): Location? {
        val location = locate(instruction.declaringClass, instruction.line) ?: return null
        val line = location.line ?: return location
        val name = when (instruction) {
            is MethodCall -> instruction.name.takeUnless { it.startsWith("<") }
            is ObjectCreation -> instruction.className.simpleClassName()
            is FieldStore -> when (val source = instruction.valueSource) {
                is ValueSource.Construction -> source.className.simpleClassName()
                is ValueSource.CallResult -> source.name
                null -> instruction.fieldName
            }
        } ?: return location
        val column = sources.sourceFile(instruction.declaringClass)?.let(sources::outline)?.identifierColumn(line, name)
        return location.copy(column = column)
    }

    /**
     * A line in the class's source file; null if the file isn't in this module. Lines past the end of the
     * file, as Kotlin uses for code inlined from other files, are dropped.
     */
    fun locate(classInfo: ClassInfo, line: Int?, column: Int? = null): Location? {
        val file = sources.sourceFile(classInfo) ?: return null
        val inFile = line?.takeIf { it in 1..sources.lineCount(file) }
        return Location(relativePath(file), inFile, column?.takeIf { inFile != null })
    }

    private fun String.simpleClassName(): String = substringAfterLast('.').substringAfterLast('$')

    /**
     * The first string literal with this value in the class's declaration, e.g. an annotation argument;
     * the class itself if there is none.
     */
    fun locateString(classInfo: ClassInfo, value: String): Location? {
        val file = sources.sourceFile(classInfo) ?: return null
        val declaration = sources.declaration(classInfo)
        val position = sources.outline(file)?.findString(value, declaration)
            ?: return Location(relativePath(file), declaration?.line, declaration?.column)
        return Location(relativePath(file), position.line, position.column)
    }

    fun locate(file: ResourceFile, line: Int? = null, column: Int? = null): Location =
        Location(relativePath(file.path), line, column)

    /** The start tag of the element, or the attribute if [attribute] is given and present. */
    fun locate(file: ResourceFile, element: XmlElement, attribute: String? = null): Location =
        if (attribute != null && element.hasAttribute(attribute)) {
            locate(file, element.attributeLine(attribute), element.attributeColumn(attribute))
        } else {
            locate(file, element.line, element.column)
        }

    /** The file of a [Location] made by this context: the reverse of [relativePath]. */
    fun resolve(file: String): Path? {
        val path = try {
            Path.of(file)
        } catch (e: Exception) {
            return null
        }
        if (path.isAbsolute) return path
        val relative = if (moduleDir.isEmpty()) file else file.removePrefix("$moduleDir/").takeIf { it != file } ?: return null
        return projectDir.toAbsolutePath().normalize().resolve(relative)
    }

    /**
     * Path relative to the root project, with `/` separators, so it is unambiguous in multi-module
     * builds. Files outside the module keep their absolute path.
     */
    fun relativePath(path: Path): String {
        val absolute = path.toAbsolutePath().normalize()
        val base = projectDir.toAbsolutePath().normalize()
        if (!absolute.startsWith(base)) return absolute.toString().replace(File.separatorChar, '/')
        val relative = base.relativize(absolute).toString().replace(File.separatorChar, '/')
        return if (moduleDir.isEmpty()) relative else "$moduleDir/$relative"
    }

    companion object {
        /** Studio's default for a data store: PostgreSQL's limit. */
        const val DEFAULT_DB_NAME_LENGTH = 63
    }
}
