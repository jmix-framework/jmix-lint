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
 * looked up in the [SourceOutline] of the file. A declaration that can't be found is `null`; the file
 * still helps.
 */
class SourceLocator(private val sourceDirs: List<Path>) {

    private val filesByName: Map<String, List<Path>> by lazy {
        sourceDirs.filter { Files.isDirectory(it) }
            .flatMap { dir ->
                Files.walk(dir).use { paths ->
                    paths.filter { Files.isRegularFile(it) && SourceLanguage.of(it) != null }.collect(Collectors.toList())
                }
            }
            .groupBy { it.fileName.toString() }
    }

    private val outlines = HashMap<Path, SourceOutline?>()

    private val sourceFiles = HashMap<String, Path?>()

    fun sourceFile(classInfo: ClassInfo): Path? = sourceFiles.getOrPut(classInfo.name) { findSourceFile(classInfo) }

    /** The outline of a Java or Kotlin file; null if it can't be read. */
    fun outline(file: Path): SourceOutline? = outlines.getOrPut(file.toAbsolutePath().normalize()) {
        val language = SourceLanguage.of(file) ?: return@getOrPut null
        try {
            SourceOutline.parse(String(Files.readAllBytes(file), StandardCharsets.UTF_8), language)
        } catch (e: Exception) {
            null
        }
    }

    /** The declaration of the class; null for anonymous and local classes and Kotlin file facades. */
    fun declaration(classInfo: ClassInfo): SourceDeclaration? =
        sourceFile(classInfo)?.let(::outline)?.let { type(it, classInfo) }

    /**
     * The declaration of the field or method. Kotlin property accessors and backing fields resolve to the
     * property. A constructor resolves to the constructor, or for a Kotlin primary constructor to the class.
     */
    fun declaration(member: MemberInfo): SourceDeclaration? {
        val file = sourceFile(member.declaringClass) ?: return null
        val outline = outline(file) ?: return null
        val scope = scope(outline, file, member.declaringClass)
        if (scope.isEmpty()) return null
        val kotlin = outline.language == SourceLanguage.KOTLIN
        return when (member) {
            is FieldInfo -> field(scope, if (kotlin) member.name.removeSuffix("\$delegate") else member.name)
            is MethodInfo -> when {
                member.name == "<init>" -> constructor(scope, member) ?: if (kotlin) type(outline, member.declaringClass) else null
                else -> method(scope, member, kotlin) ?: if (kotlin) accessorProperty(scope, member.name) else null
            }
        }
    }

    /**
     * True if the member is written in its class's source file. Used to tell a method written in the
     * source from one that entity enhancement added to an enhanced class.
     */
    fun declares(member: MemberInfo): Boolean {
        val declaration = declaration(member) ?: return false
        return when (member) {
            is FieldInfo -> declaration.kind == DeclarationKind.FIELD
            is MethodInfo -> declaration.kind == DeclarationKind.FUNCTION
        }
    }

    fun lineCount(file: Path): Int = outline(file)?.lineCount ?: 0

    private fun findSourceFile(classInfo: ClassInfo): Path? {
        val fileName = classInfo.sourceFileName ?: return null
        val packagePath = classInfo.packageName.replace('.', '/')
        sourceDirs.map { it.resolve(packagePath).resolve(fileName) }
            .firstOrNull { Files.isRegularFile(it) }
            ?.let { return it }
        // Kotlin files don't have to live in their package's directory.
        val candidates = filesByName[fileName].orEmpty()
            .filter { outline(it)?.packageName.let { name -> name == null || name == classInfo.packageName } }
        return candidates.singleOrNull()
            ?: candidates.firstOrNull { file -> outline(file)?.let { type(it, classInfo) } != null }
    }

    /** The type whose binary name is the class's: `Outer$Inner` is the type `Inner` in `Outer`. */
    private fun type(outline: SourceOutline, classInfo: ClassInfo): SourceDeclaration? {
        val path = classInfo.name.substringAfterLast('.').split('$')
        // Kotlin interfaces keep the bodies of their methods in a nested `DefaultImpls` class
        return outline.type(if (path.size > 1 && path.last() == "DefaultImpls") path.dropLast(1) else path)
    }

    /** Declarations that can be members of the class. */
    private fun scope(outline: SourceOutline, file: Path, classInfo: ClassInfo): List<SourceDeclaration> {
        val type = type(outline, classInfo)
        if (outline.language == SourceLanguage.JAVA) return type?.children.orEmpty()
        if (type != null) {
            // Constants, @JvmField properties and @JvmStatic functions of a companion are members of its class too
            return type.children + type.children.filter { it.isCompanion }.flatMap { it.children }
        }
        // A file facade: `CustomerKt`, or the name given by @file:JvmName
        val facade = file.fileName.toString().removeSuffix(".kt") + "Kt"
        val jvmName = outline.fileAnnotations.firstOrNull { it.simpleName == "JvmName" }?.stringArguments?.firstOrNull()
        return if (classInfo.simpleName == facade || classInfo.simpleName == jvmName) {
            outline.declarations.filter { it.kind != DeclarationKind.TYPE }
        } else {
            emptyList()
        }
    }

    private fun field(scope: List<SourceDeclaration>, name: String): SourceDeclaration? =
        scope.firstOrNull { it.kind == DeclarationKind.FIELD && it.name == name }

    /**
     * The function with the method's name. Overloads are told apart by the line of the method body, then
     * by the number of parameters.
     */
    private fun method(scope: List<SourceDeclaration>, method: MethodInfo, kotlin: Boolean): SourceDeclaration? {
        // Kotlin mangles names of internal functions (`name$module`) and of functions with value class parameters (`name-hash`)
        val name = if (kotlin) method.name.substringBefore('$').substringBefore('-') else method.name
        val candidates = scope.filter { it.kind == DeclarationKind.FUNCTION && it.name == name }
        if (candidates.size <= 1) return candidates.firstOrNull()
        method.firstLine?.let { line -> candidates.firstOrNull { line in it.startLine..it.endLine }?.let { return it } }
        return candidates.firstOrNull { it.parameterCount == method.parameterTypeNames.size } ?: candidates.first()
    }

    /** The constructor whose body holds the first line of the method's code, else the one with as many parameters. */
    private fun constructor(scope: List<SourceDeclaration>, method: MethodInfo): SourceDeclaration? {
        val candidates = scope.filter { it.kind == DeclarationKind.CONSTRUCTOR }
        method.firstLine?.let { line -> candidates.firstOrNull { line in it.startLine..it.endLine }?.let { return it } }
        return candidates.firstOrNull { it.parameterCount == method.parameterTypeNames.size }
    }

    /** The Kotlin property of a getter or setter: `getName` and `setName` of `name`, `isActive` of `isActive`. */
    private fun accessorProperty(scope: List<SourceDeclaration>, methodName: String): SourceDeclaration? {
        val base = when {
            methodName.startsWith("get") || methodName.startsWith("set") -> methodName.substring(3)
            methodName.startsWith("is") -> return field(scope, methodName)
            else -> return null
        }
        if (base.isEmpty()) return null
        return listOf(base.replaceFirstChar { it.lowercaseChar() }, base, "is$base").firstNotNullOfOrNull { field(scope, it) }
    }
}
