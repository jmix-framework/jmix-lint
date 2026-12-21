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

package io.jmix.lint.core

import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.ClasspathIndex
import io.jmix.lint.core.bytecode.FieldStore
import io.jmix.lint.core.bytecode.Instruction
import io.jmix.lint.core.bytecode.LambdaCreation
import io.jmix.lint.core.bytecode.MemberInfo
import io.jmix.lint.core.bytecode.MethodCall
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.bytecode.ObjectCreation
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.bytecode.StaticFieldRead
import io.jmix.lint.core.bytecode.ValueSource
import io.jmix.lint.core.jmix.CLASSPATH_INDEX_ANNOTATIONS
import io.jmix.lint.core.resource.ModuleConfigs
import io.jmix.lint.core.resource.ProjectResources
import io.jmix.lint.core.resource.ResourceFile
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.source.SourceDeclaration
import io.jmix.lint.core.source.SourceLocator
import io.jmix.lint.core.source.SourcePosition
import java.io.File
import java.nio.file.Path

/**
 * Everything rules may read about one module.
 *
 * [classesDirs] hold the module's own classes as compiled, before entity enhancement.
 * [classpath] holds dependencies, including other modules; entity classes there are already enhanced.
 * [projectClasspath] are the entries of [classpath] that are other modules of the same Gradle build, and
 * [projectClasspathModules] tells which module each belongs to. [projectResources] are the resource directories
 * of those modules, which the compile classpath doesn't have.
 *
 * @property module Gradle path of the module in the build tree, e.g. `:core`, or `:addon:core` in a composite that
 * includes the build `addon`; `:` for the root project
 * @property moduleDir the module's directory relative to the root project of the outermost build (of a composite,
 * the build that includes the others), with `/` separators; empty for that root project
 */
class LintContext(
    val projectDir: Path,
    val classesDirs: List<Path>,
    val sourceDirs: List<Path> = emptyList(),
    val resourceDirs: List<Path> = emptyList(),
    val classpath: List<Path> = emptyList(),
    val projectClasspath: List<Path> = emptyList(),
    val projectClasspathModules: Map<Path, String> = emptyMap(),
    val projectResources: List<Path> = emptyList(),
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

    /** The annotated classes of [classpath] that rules compare the module's classes with; created on first use. */
    val classpathIndex: ClasspathIndex by lazy {
        ClasspathIndex(classpath, projectClasspath, CLASSPATH_INDEX_ANNOTATIONS, projectClasspathModules)
    }

    val sources: SourceLocator by lazy { SourceLocator(sourceDirs) }

    /** Created on first use; one per run. */
    val resources: ProjectResources by lazy { ProjectResources(resourceDirs) }

    /** The configuration files of the Jmix modules on [classpath] and in [projectResources]; one per run. */
    val moduleConfigs: ModuleConfigs by lazy { ModuleConfigs(classpath + projectResources) }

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
     * The annotation of type [typeName] on the field or method in its source file: the one at [index] among
     * those of that type, as for a repeated annotation, and the value of the first of [arguments] that is
     * written. The member itself if the annotation isn't found there.
     */
    fun locateAnnotation(member: MemberInfo, typeName: String, index: Int = 0, vararg arguments: String): Location? {
        val location = locate(member) ?: return null
        val declaration = sources.declaration(member) ?: return location
        return locateAnnotation(member.declaringClass, declaration, typeName, index, arguments) ?: location
    }

    /** Like the member variant, for an annotation of the class; the class itself if it isn't found. */
    fun locateAnnotation(classInfo: ClassInfo, typeName: String, index: Int = 0, vararg arguments: String): Location? {
        val location = locate(classInfo) ?: return null
        val declaration = sources.declaration(classInfo) ?: return location
        return locateAnnotation(classInfo, declaration, typeName, index, arguments) ?: location
    }

    private fun locateAnnotation(
        classInfo: ClassInfo,
        declaration: SourceDeclaration,
        typeName: String,
        index: Int,
        arguments: Array<out String>,
    ): Location? {
        val file = sources.sourceFile(classInfo) ?: return null
        val outline = sources.outline(file) ?: return null
        val annotation = declaration.annotations.filter { outline.refersTo(it, typeName) }.getOrNull(index) ?: return null
        val position = arguments.firstNotNullOfOrNull(annotation.namedArguments::get)
            ?: SourcePosition(annotation.line, annotation.column)
        return Location(relativePath(file), position.line, position.column)
    }

    /**
     * Where the instruction is; null if the class's source file isn't in this module. The column is that
     * of the called method's or created class's name, if it is on the line.
     */
    fun locate(instruction: Instruction): Location? {
        val name = when (instruction) {
            is MethodCall -> instruction.name.takeUnless { it.startsWith("<") }
            is ObjectCreation -> instruction.className.simpleClassName()
            is LambdaCreation -> null
            is StaticFieldRead -> instruction.fieldName
            is FieldStore -> when (val source = instruction.valueSource) {
                is ValueSource.Construction -> source.className.simpleClassName()
                is ValueSource.CallResult -> source.name
                null -> instruction.fieldName
            }
        }
        return locate(instruction, name)
    }

    /** Where the instruction is, with the column of [identifier] if it is on the line. */
    fun locate(instruction: Instruction, identifier: String?): Location? {
        val location = locate(instruction.declaringClass, instruction.line) ?: return null
        val line = location.line ?: return location
        identifier ?: return location
        val column = sources.sourceFile(instruction.declaringClass)?.let(sources::outline)?.identifierColumn(line, identifier)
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

    /**
     * The first [identifier] in the declaration of the member up to its body, such as a type of a field or
     * a parameter; the member itself if it isn't found there.
     */
    fun locateIdentifier(member: MemberInfo, identifier: String): Location? = locateIdentifier(member, identifier, 0)

    /**
     * The [occurrence]-th (from 0) [identifier] in the declaration of the member up to its body, such as the
     * type of the second of two parameters of one type; the first if there are fewer.
     */
    fun locateIdentifier(member: MemberInfo, identifier: String, occurrence: Int): Location? {
        val location = locate(member) ?: return null
        val declaration = sources.declaration(member) ?: return location
        return locateIdentifier(member.declaringClass, declaration, identifier, occurrence) ?: location
    }

    /** Like the member variant, in the header of the class: its name, supertypes and Kotlin primary constructor. */
    fun locateIdentifier(classInfo: ClassInfo, identifier: String): Location? {
        val location = locate(classInfo) ?: return null
        val declaration = sources.declaration(classInfo) ?: return location
        return locateIdentifier(classInfo, declaration, identifier, 0) ?: location
    }

    private fun locateIdentifier(classInfo: ClassInfo, declaration: SourceDeclaration, identifier: String, occurrence: Int): Location? {
        val file = sources.sourceFile(classInfo) ?: return null
        val outline = sources.outline(file) ?: return null
        val positions = outline.headerLines(declaration).flatMap { line -> outline.identifierColumns(line, identifier).map { line to it } }
        val (line, column) = positions.getOrNull(occurrence) ?: positions.firstOrNull() ?: return null
        return Location(relativePath(file), line, column)
    }

    /**
     * The declaration of a local variable whose first value is assigned on [line], below it: the nearest line
     * above, down to [firstLine], that names both [typeIdentifier] and [variableName], the type first in Java
     * and second in Kotlin. Located at the type; null if there is no such line.
     */
    fun locateVariableDeclaration(classInfo: ClassInfo, line: Int, firstLine: Int, typeIdentifier: String, variableName: String): Location? {
        val file = sources.sourceFile(classInfo) ?: return null
        val outline = sources.outline(file) ?: return null
        for (candidate in line - 1 downTo maxOf(firstLine, 1)) {
            val typeColumn = outline.identifierColumn(candidate, typeIdentifier) ?: continue
            val nameColumns = outline.identifierColumns(candidate, variableName)
            val declared = if (classInfo.isKotlin) nameColumns.any { it < typeColumn } else nameColumns.any { it > typeColumn }
            if (declared) return Location(relativePath(file), candidate, typeColumn)
        }
        return null
    }

    /**
     * The first [identifier] on [line] or one of the [lines] - 1 lines after it, such as a type in a
     * declaration that spans lines; the line itself if it isn't found there.
     */
    fun locateIdentifier(classInfo: ClassInfo, line: Int?, identifier: String, lines: Int = 1): Location? {
        val location = locate(classInfo, line) ?: return null
        val start = location.line ?: return location
        val outline = sources.sourceFile(classInfo)?.let(sources::outline) ?: return location
        for (candidate in start until start + lines) {
            outline.identifierColumn(candidate, identifier)?.let { return locate(classInfo, candidate, it) }
        }
        return location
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
        val relative = if (moduleDir.isEmpty()) file else ReportPaths.relativize(moduleDir, file) ?: return null
        return projectDir.toAbsolutePath().normalize().resolve(relative).normalize()
    }

    /**
     * Path relative to the root project, with `/` separators, so it is unambiguous in multi-module
     * builds and doesn't depend on where the project is. A file outside the module, in a source directory
     * that a build script adds, starts with `..` if it is outside the root project too.
     */
    fun relativePath(path: Path): String {
        val absolute = path.toAbsolutePath().normalize()
        val base = projectDir.toAbsolutePath().normalize()
        val relative = try {
            base.relativize(absolute).toString().replace(File.separatorChar, '/')
        } catch (e: IllegalArgumentException) {
            // Another drive on Windows: no relative path leads there
            return absolute.toString().replace(File.separatorChar, '/')
        }
        return if (moduleDir.isEmpty()) relative else ReportPaths.normalize("$moduleDir/$relative")
    }

    companion object {
        /** Studio's default for a data store: PostgreSQL's limit. */
        const val DEFAULT_DB_NAME_LENGTH = 63
    }
}
