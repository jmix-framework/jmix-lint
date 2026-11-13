package io.jmix.lint.core

import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.Instruction
import io.jmix.lint.core.bytecode.MemberInfo
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.resource.ProjectResources
import io.jmix.lint.core.resource.ResourceFile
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
) {
    /** Created on first use; one per run. */
    val classes: ProjectClasses by lazy { ProjectClasses(classesDirs, classpath) }

    val sources: SourceLocator by lazy { SourceLocator(sourceDirs) }

    /** Created on first use; one per run. */
    val resources: ProjectResources by lazy { ProjectResources(resourceDirs) }

    /** Where the class is declared; null if its source file isn't in this module. */
    fun locate(classInfo: ClassInfo): Location? =
        sources.sourceFile(classInfo)?.let { Location(relativePath(it), sources.line(classInfo)) }

    /** Where the field or method is declared; null if its source file isn't in this module. */
    fun locate(member: MemberInfo): Location? =
        sources.sourceFile(member.declaringClass)?.let { Location(relativePath(it), sources.line(member)) }

    /** Where the instruction is; null if the class's source file isn't in this module. */
    fun locate(instruction: Instruction): Location? = locate(instruction.declaringClass, instruction.line)

    /**
     * A line in the class's source file; null if the file isn't in this module. Lines past the end of the
     * file, as Kotlin uses for code inlined from other files, are dropped.
     */
    fun locate(classInfo: ClassInfo, line: Int?): Location? {
        val file = sources.sourceFile(classInfo) ?: return null
        return Location(relativePath(file), line?.takeIf { it in 1..sources.lineCount(file) })
    }

    /** The first line of the class's source file that contains [text]; the class line if none does. */
    fun locate(classInfo: ClassInfo, text: String): Location? {
        val file = sources.sourceFile(classInfo) ?: return null
        return Location(relativePath(file), sources.lineContaining(file, text) ?: sources.line(classInfo))
    }

    fun locate(file: ResourceFile, line: Int? = null): Location = Location(relativePath(file.path), line)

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
}
