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

enum class DeclarationKind { TYPE, FUNCTION, CONSTRUCTOR, FIELD }

data class SourcePosition(val line: Int, val column: Int)

/** An annotation as written in the source. */
class SourceAnnotation internal constructor(
    /** The name as written, e.g. `Suppress` or `kotlin.Suppress`. */
    val name: String,
    /** Kotlin use-site target, e.g. `file` in `@file:Suppress`. */
    val useSiteTarget: String?,
    /** Values of the string literals among the arguments. */
    val stringArguments: List<String>,
    /** Line and column of the `@`. */
    val line: Int,
    val column: Int = 1,
    /** Where the value of each named argument starts, e.g. `"x"` in `name = "x"`. */
    val namedArguments: Map<String, SourcePosition> = emptyMap(),
) {
    val simpleName: String
        get() = name.substringAfterLast('.')

    override fun toString(): String = "@$name$stringArguments"
}

class SourceComment internal constructor(val text: String, val line: Int) {
    override fun toString(): String = "$line: $text"
}

/**
 * A declaration found in a source file: a class-like type, a function, a constructor, or a field (Java
 * fields, enum constants and record components, Kotlin properties and enum entries).
 *
 * @property line line of the name
 * @property column column of the name
 * @property startLine first line, annotations and modifiers included
 * @property endLine last line, body included
 */
class SourceDeclaration internal constructor(
    val kind: DeclarationKind,
    val name: String,
    val line: Int,
    val column: Int,
    val startLine: Int,
    val endLine: Int,
    val annotations: List<SourceAnnotation>,
    /** The Javadoc comment right before the declaration (Java only). */
    val docComment: SourceComment?,
    /** Number of parameters of a function or constructor. */
    val parameterCount: Int?,
    val parent: SourceDeclaration?,
    /** Code token index of the `{` that opens a block body; -1 if there is none. */
    internal val bodyStart: Int,
) {
    /** A Kotlin companion object. */
    internal var isCompanion: Boolean = false

    internal val mutableChildren = mutableListOf<SourceDeclaration>()

    val children: List<SourceDeclaration>
        get() = mutableChildren

    val depth: Int
        get() = generateSequence(parent) { it.parent }.count()

    /** This declaration and the ones around it, innermost first. */
    fun enclosing(): Sequence<SourceDeclaration> = generateSequence(this) { it.parent }

    internal fun withDescendants(): Sequence<SourceDeclaration> =
        sequenceOf(this) + children.asSequence().flatMap { it.withDescendants() }

    override fun toString(): String = "$kind $name at $line:$column ($startLine-$endLine)"
}

/** What precedes the innermost statement around a line in a Java method body. */
internal class JavaStatement(
    /** The line comment right before the statement, if any. */
    val comment: SourceComment?,
    /** Annotations of a local variable declared by the statement. */
    val annotations: List<SourceAnnotation>,
)

/**
 * The declarations of one Java or Kotlin source file. Bodies of functions aren't parsed: local
 * declarations aren't listed.
 */
class SourceOutline internal constructor(
    val language: SourceLanguage,
    /** The package, empty for the default package. */
    val packageName: String,
    val declarations: List<SourceDeclaration>,
    /** Kotlin `@file:` annotations. */
    val fileAnnotations: List<SourceAnnotation>,
    /** Imported names as written, e.g. `javax.annotation.processing.Generated` or `java.util.*`. */
    val imports: List<String>,
    private val index: TokenIndex,
) {
    val lineCount: Int
        get() = index.lines.lineCount

    fun allDeclarations(): Sequence<SourceDeclaration> = declarations.asSequence().flatMap { it.withDescendants() }

    /** The type with this path of simple names, outermost first, e.g. `[Outer, Inner]`. */
    fun type(path: List<String>): SourceDeclaration? {
        var candidates = declarations
        var found: SourceDeclaration? = null
        for (name in path) {
            found = candidates.firstOrNull { it.kind == DeclarationKind.TYPE && it.name == name } ?: return null
            candidates = found.children
        }
        return found
    }

    /** The declaration whose name is at this position. */
    fun declarationNamedAt(line: Int, column: Int): SourceDeclaration? =
        allDeclarations().firstOrNull { it.line == line && it.column == column }

    /** The innermost declaration whose lines include [line]. */
    fun declarationAt(line: Int): SourceDeclaration? =
        allDeclarations().filter { line in it.startLine..it.endLine }
            .maxWithOrNull(compareBy<SourceDeclaration> { it.depth }.thenBy { -(it.endLine - it.startLine) })

    /**
     * True if [annotation] is the annotation [typeName]: written with that name, or with its simple name
     * imported by name or by package, or declared in the same package.
     */
    fun refersTo(annotation: SourceAnnotation, typeName: String): Boolean {
        if (annotation.name == typeName) return true
        val simpleName = typeName.substringAfterLast('.')
        val packageName = typeName.substringBeforeLast('.', "")
        return annotation.name == simpleName &&
            (typeName in imports || "$packageName.*" in imports || packageName == this.packageName)
    }

    /** The first string literal with this value within the lines of [scope], or in the whole file. */
    fun findString(value: String, scope: SourceDeclaration? = null): SourcePosition? {
        val lines = scope?.let { it.startLine..it.endLine }
        return index.code.indices.firstOrNull { k ->
            val token = index.code[k]
            token.kind == TokenKind.STRING && (lines == null || index.line(k) in lines) && token.stringValue() == value
        }?.let { SourcePosition(index.line(it), index.column(it)) }
    }

    /**
     * The lines of the declaration up to its body: the name, parameters, supertypes, type and initializer;
     * annotations before the name are left out.
     */
    fun headerLines(declaration: SourceDeclaration): IntRange =
        declaration.line..(declaration.bodyStart.takeIf { it >= 0 }?.let(index::line) ?: declaration.endLine)

    /** Column of the first identifier [name] on [line]. */
    fun identifierColumn(line: Int, name: String): Int? = identifierColumns(line, name).firstOrNull()

    /** Columns of the identifiers [name] on [line], in order. */
    fun identifierColumns(line: Int, name: String): List<Int> {
        if (line !in 1..lineCount) return emptyList()
        var k = index.firstTokenOnLine(line, 0, index.code.size) ?: return emptyList()
        val columns = mutableListOf<Int>()
        while (k < index.code.size && index.line(k) == line) {
            if (index.identifier(k, name)) columns += index.column(k)
            k++
        }
        return columns
    }

    internal fun javaStatement(line: Int, function: SourceDeclaration): JavaStatement? =
        if (language == SourceLanguage.JAVA) JavaOutlineBuilder(index).statement(line, function) else null

    companion object {
        fun parse(text: String, language: SourceLanguage): SourceOutline {
            val index = TokenIndex(text, language)
            return when (language) {
                SourceLanguage.JAVA -> JavaOutlineBuilder(index).build()
                SourceLanguage.KOTLIN -> KotlinOutlineBuilder(index).build()
            }
        }
    }
}

/** The code tokens of a file, with the comments between them and the matching brackets. */
internal class TokenIndex(text: String, val language: SourceLanguage) {
    val lines = LineMap(text)
    val code: List<Token>

    /** Comments between code token `k - 1` and `k`; the last entry holds the comments after the last token. */
    val commentsBefore: List<List<Token>>

    /** For `(`, `[` and `{`, the index of the matching closing token, and the other way round; -1 if none. */
    val match: IntArray

    init {
        val all = SourceLexer(text, language).tokenize()
        val codeTokens = mutableListOf<Token>()
        val comments = mutableListOf<List<Token>>()
        var pending = mutableListOf<Token>()
        for (token in all) {
            if (token.isComment) {
                pending += token
            } else {
                codeTokens += token
                comments += pending
                pending = mutableListOf()
            }
        }
        comments += pending
        code = codeTokens
        commentsBefore = comments
        match = IntArray(code.size) { -1 }
        val stack = ArrayDeque<Int>()
        for (k in code.indices) {
            val token = code[k]
            if (token.kind != TokenKind.SYMBOL) continue
            when (token.text) {
                "(", "[", "{" -> stack.addLast(k)
                ")", "]", "}" -> {
                    val opening = when (token.text) { ")" -> "("; "]" -> "["; else -> "{" }
                    val top = stack.lastOrNull()
                    if (top != null && code[top].text == opening) {
                        stack.removeLast()
                        match[top] = k
                        match[k] = top
                    }
                }
            }
        }
    }

    fun line(k: Int): Int = lines.line(code[k].start)

    fun column(k: Int): Int = lines.column(code[k].start)

    /** Line of the last character of token [k]. */
    fun endLine(k: Int): Int = lines.line(code[k].end - 1)

    fun symbol(k: Int, text: String): Boolean =
        k in code.indices && code[k].kind == TokenKind.SYMBOL && code[k].text == text

    fun identifier(k: Int, text: String? = null): Boolean =
        k in code.indices && code[k].kind == TokenKind.IDENTIFIER && (text == null || code[k].text == text)

    fun isOpener(k: Int): Boolean = symbol(k, "(") || symbol(k, "[") || symbol(k, "{")

    /** The index after the group that opens at [k]; `k + 1` if [k] doesn't open a closed group. */
    fun afterGroup(k: Int): Int = if (isOpener(k) && match[k] > k) match[k] + 1 else k + 1

    fun firstOnLine(k: Int): Boolean = k == 0 || line(k) > endLine(k - 1)

    /**
     * The index after the type arguments that open with `<` at [k], or -1 if they don't close before a
     * token that can't be part of them. `->` inside Kotlin function types is not a closing `>`.
     */
    fun skipAngles(k: Int): Int {
        var depth = 0
        var j = k
        while (j < code.size) {
            when {
                symbol(j, "<") -> depth++
                symbol(j, ">") && !(symbol(j - 1, "-") && code[j - 1].end == code[j].start) -> {
                    depth--
                    if (depth == 0) return j + 1
                }
                symbol(j, ";") || symbol(j, "{") || symbol(j, "}") || symbol(j, "=") -> return -1
                isOpener(j) -> {
                    j = afterGroup(j)
                    continue
                }
            }
            j++
        }
        return -1
    }

    /** First code token in `[from, to)` that starts on [line]. */
    fun firstTokenOnLine(line: Int, from: Int, to: Int): Int? {
        val lineStart = lines.lineStart(line)
        var low = from
        var high = to
        while (low < high) {
            val middle = (low + high) ushr 1
            if (code[middle].start < lineStart) low = middle + 1 else high = middle
        }
        return low.takeIf { it < to && line(it) == line }
    }

    fun comment(token: Token): SourceComment = SourceComment(token.text, lines.line(token.start))

    /** The parameters of the group opening at [open]: number of top-level commas plus one, or zero. */
    fun parameterCount(open: Int): Int {
        val close = match[open].takeIf { it > open } ?: return 0
        if (close == open + 1) return 0
        var count = 1
        var k = open + 1
        while (k < close) {
            k = when {
                symbol(k, ",") -> { count++; k + 1 }
                isOpener(k) -> afterGroup(k)
                symbol(k, "<") -> skipAngles(k).takeIf { it > 0 } ?: (k + 1)
                else -> k + 1
            }
        }
        return count
    }
}

/** Shared by the Java and Kotlin outline builders. */
internal abstract class OutlineBuilder(protected val index: TokenIndex) {
    protected val code: List<Token> = index.code

    /**
     * Parses the annotation at [k] (`@`); returns it and the index after it. A Kotlin `@[A B]` yields
     * several annotations.
     */
    protected fun annotationAt(k: Int): Pair<List<SourceAnnotation>, Int>? {
        if (!index.symbol(k, "@")) return null
        val kotlin = index.language == SourceLanguage.KOTLIN
        var i = k + 1
        var useSiteTarget: String? = null
        if (kotlin && index.identifier(i) && index.symbol(i + 1, ":") && code[i].text in USE_SITE_TARGETS) {
            useSiteTarget = code[i].text
            i += 2
        }
        if (kotlin && index.symbol(i, "[")) {
            val close = index.match[i].takeIf { it > i } ?: return null
            val annotations = mutableListOf<SourceAnnotation>()
            var j = i + 1
            while (j < close) {
                val (annotation, next) = annotationBody(j, useSiteTarget, index.line(k), index.column(k)) ?: break
                annotations += annotation
                j = next
            }
            return annotations to close + 1
        }
        val (annotation, next) = annotationBody(i, useSiteTarget, index.line(k), index.column(k)) ?: return null
        return listOf(annotation) to next
    }

    /** The name and arguments of an annotation starting at [from]. */
    private fun annotationBody(from: Int, useSiteTarget: String?, line: Int, column: Int): Pair<SourceAnnotation, Int>? {
        var i = from
        if (!index.identifier(i)) return null
        val name = StringBuilder(code[i].text)
        i++
        while (index.symbol(i, ".") && index.identifier(i + 1)) {
            name.append('.').append(code[i + 1].text)
            i += 2
        }
        val arguments = mutableListOf<String>()
        val namedArguments = mutableMapOf<String, SourcePosition>()
        if (index.symbol(i, "(") && index.match[i] > i) {
            val close = index.match[i]
            for (j in i + 1 until close) code[j].stringValue()?.let(arguments::add)
            // Named arguments at the top level of the parentheses; nested brackets are skipped
            var j = i + 1
            while (j < close) {
                if (code[j].text in OPENING_BRACKETS && index.match[j] > j) {
                    j = index.match[j] + 1
                    continue
                }
                if (index.identifier(j) && index.symbol(j + 1, "=") && !index.symbol(j + 2, "=") && j + 2 < close) {
                    namedArguments.putIfAbsent(code[j].text, SourcePosition(index.line(j + 2), index.column(j + 2)))
                }
                j++
            }
            i = close + 1
        }
        return SourceAnnotation(name.toString(), useSiteTarget, arguments, line, column, namedArguments) to i
    }

    protected fun declaration(
        kind: DeclarationKind,
        name: String,
        nameIndex: Int,
        start: Int,
        end: Int,
        annotations: List<SourceAnnotation>,
        parent: SourceDeclaration?,
        parameterCount: Int? = null,
        body: Int = -1,
    ): SourceDeclaration {
        val doc = if (index.language == SourceLanguage.JAVA) {
            index.commentsBefore[start].lastOrNull { it.kind == TokenKind.DOC_COMMENT }?.let(index::comment)
        } else {
            null
        }
        return SourceDeclaration(
            kind, name, index.line(nameIndex), index.column(nameIndex), index.line(start),
            index.endLine(end.coerceIn(start, code.size - 1)), annotations, doc, parameterCount, parent, body,
        )
    }

    private companion object {
        val USE_SITE_TARGETS = setOf("file", "field", "property", "get", "set", "param", "setparam", "receiver", "delegate", "all")
        val OPENING_BRACKETS = setOf("(", "[", "{")
    }
}

internal class JavaOutlineBuilder(index: TokenIndex) : OutlineBuilder(index) {
    private val imports = mutableListOf<String>()
    private var packageName = ""

    fun build(): SourceOutline {
        val top = mutableListOf<SourceDeclaration>()
        members(0, code.size, null, top, enumBody = false)
        return SourceOutline(SourceLanguage.JAVA, packageName, top, emptyList(), imports, index)
    }

    private fun members(from: Int, to: Int, parent: SourceDeclaration?, out: MutableList<SourceDeclaration>, enumBody: Boolean) {
        var i = if (enumBody) enumConstants(from, to, parent, out) else from
        while (i < to) {
            if (index.symbol(i, ";")) {
                i++
                continue
            }
            if (parent == null && (index.identifier(i, "package") || index.identifier(i, "import"))) {
                val end = statementEnd(i, to)
                if (index.identifier(i, "import")) {
                    val first = if (index.identifier(i + 1, "static") && index.identifier(i + 2)) i + 2 else i + 1
                    imports += (first until end).joinToString("") { code[it].text }
                } else {
                    packageName = (i + 1 until end).joinToString("") { code[it].text }
                }
                i = end + 1
                continue
            }
            val start = i
            val annotations = mutableListOf<SourceAnnotation>()
            while (i < to) {
                if (index.symbol(i, "@") && !index.identifier(i + 1, "interface")) {
                    val (annotation, next) = annotationAt(i) ?: break
                    annotations += annotation
                    i = next
                    continue
                }
                if (index.identifier(i) && code[i].text in MODIFIERS) {
                    i++
                    continue
                }
                if (index.identifier(i, "non") && index.symbol(i + 1, "-") && index.identifier(i + 2, "sealed")) {
                    i += 3
                    continue
                }
                break
            }
            if (i >= to) break
            i = when {
                index.symbol(i, "{") -> index.afterGroup(i)
                index.symbol(i, "@") && index.identifier(i + 1, "interface") -> type(start, i + 1, to, parent, out, annotations)
                index.identifier(i) && code[i].text in TYPE_KEYWORDS && index.identifier(i + 1) ->
                    type(start, i, to, parent, out, annotations)
                else -> member(start, i, to, parent, out, annotations)
            }
        }
    }

    private fun type(
        start: Int, keyword: Int, to: Int, parent: SourceDeclaration?, out: MutableList<SourceDeclaration>,
        annotations: List<SourceAnnotation>,
    ): Int {
        val nameIndex = keyword + 1
        val record = code[keyword].text == "record"
        var j = nameIndex + 1
        var header = -1
        while (j < to && !index.symbol(j, "{")) {
            j = when {
                index.symbol(j, "(") -> {
                    if (record && header < 0) header = j
                    index.afterGroup(j)
                }
                index.symbol(j, "<") -> index.skipAngles(j).takeIf { it > 0 } ?: (j + 1)
                index.symbol(j, ";") -> break
                else -> j + 1
            }
        }
        val open = if (index.symbol(j, "{")) j else -1
        val close = if (open >= 0 && index.match[open] > open) index.match[open] else j.coerceAtMost(to - 1)
        val declaration = declaration(DeclarationKind.TYPE, code[nameIndex].text, nameIndex, start, close, annotations, parent)
        out += declaration
        if (header >= 0) recordComponents(header, declaration)
        if (open >= 0) members(open + 1, close, declaration, declaration.mutableChildren, enumBody = code[keyword].text == "enum")
        return close + 1
    }

    private fun recordComponents(open: Int, record: SourceDeclaration) {
        val close = index.match[open].takeIf { it > open } ?: return
        var segment = open + 1
        var k = open + 1
        while (k <= close) {
            if (k == close || index.symbol(k, ",")) {
                var i = segment
                val annotations = mutableListOf<SourceAnnotation>()
                while (index.symbol(i, "@")) {
                    val (annotation, next) = annotationAt(i) ?: break
                    annotations += annotation
                    i = next
                }
                val nameIndex = (k - 1 downTo i).firstOrNull { index.identifier(it) }
                if (nameIndex != null && k > segment) {
                    record.mutableChildren += declaration(DeclarationKind.FIELD, code[nameIndex].text, nameIndex, segment, k - 1, annotations, record)
                }
                segment = k + 1
                k++
                continue
            }
            k = when {
                index.isOpener(k) -> index.afterGroup(k)
                index.symbol(k, "<") -> index.skipAngles(k).takeIf { it > 0 } ?: (k + 1)
                else -> k + 1
            }
        }
    }

    private fun member(
        start: Int, first: Int, to: Int, parent: SourceDeclaration?, out: MutableList<SourceDeclaration>,
        annotations: List<SourceAnnotation>,
    ): Int {
        var j = first
        while (j < to) {
            if (index.symbol(j, "(") || index.symbol(j, "=") || index.symbol(j, ";") || index.symbol(j, ",") || index.symbol(j, "{")) break
            j = when {
                index.symbol(j, "<") -> index.skipAngles(j).takeIf { it > 0 } ?: (j + 1)
                index.symbol(j, "[") -> index.afterGroup(j)
                else -> j + 1
            }
        }
        if (j >= to) return to
        if (index.symbol(j, "{")) {
            val end = index.match[j].takeIf { it > j } ?: return to
            if (j == first + 1 && index.identifier(first) && parent != null && code[first].text == parent.name) {
                val components = parent.children.count { it.kind == DeclarationKind.FIELD }
                out += declaration(DeclarationKind.CONSTRUCTOR, parent.name, first, start, end, annotations, parent, components, j)
            }
            return end + 1
        }
        if (index.symbol(j, "(")) {
            val nameIndex = j - 1
            val close = index.match[j].takeIf { it > j } ?: return to
            if (!index.identifier(nameIndex)) return close + 1
            var k = close + 1
            var body = -1
            while (k < to) {
                if (index.symbol(k, "{")) {
                    body = k
                    break
                }
                if (index.symbol(k, ";")) break
                k = if (index.isOpener(k)) index.afterGroup(k) else k + 1
            }
            val end = if (body >= 0) index.match[body].takeIf { it > body } ?: (to - 1) else k.coerceAtMost(to - 1)
            val kind = if (parent != null && code[nameIndex].text == parent.name) DeclarationKind.CONSTRUCTOR else DeclarationKind.FUNCTION
            out += declaration(kind, code[nameIndex].text, nameIndex, start, end, annotations, parent, index.parameterCount(j), body)
            return end + 1
        }
        // One or more fields, up to the ';'
        val names = mutableListOf<Int>()
        var nameIndex = j - 1
        while (index.symbol(nameIndex, "]") && index.match[nameIndex] in 0 until nameIndex) nameIndex = index.match[nameIndex] - 1
        if (index.identifier(nameIndex)) names += nameIndex
        var k = j
        while (k < to && !index.symbol(k, ";")) {
            k = when {
                index.symbol(k, "=") -> initializerEnd(k + 1, to)
                index.symbol(k, ",") -> {
                    if (index.identifier(k + 1)) names += k + 1
                    k + 2
                }
                index.isOpener(k) -> index.afterGroup(k)
                else -> k + 1
            }
        }
        val end = k.coerceAtMost(to - 1)
        names.forEach { out += declaration(DeclarationKind.FIELD, code[it].text, it, start, end, annotations, parent) }
        return end + 1
    }

    /** The `,` or `;` that ends a field initializer starting at [from]. */
    private fun initializerEnd(from: Int, to: Int): Int {
        var k = from
        while (k < to && !index.symbol(k, ",") && !index.symbol(k, ";")) {
            k = when {
                index.isOpener(k) -> index.afterGroup(k)
                // Type arguments of a constructor or method call: new HashMap<A, B>(), List.<A, B>of()
                index.symbol(k, "<") && (index.identifier(k - 1) || index.symbol(k - 1, ".")) -> {
                    val after = index.skipAngles(k)
                    if (after > 0 && (index.symbol(after, "(") || index.identifier(after))) after else k + 1
                }
                else -> k + 1
            }
        }
        return k
    }

    private fun enumConstants(from: Int, to: Int, parent: SourceDeclaration?, out: MutableList<SourceDeclaration>): Int {
        var i = from
        while (i < to) {
            if (index.symbol(i, ";")) return i + 1
            val start = i
            val annotations = mutableListOf<SourceAnnotation>()
            while (index.symbol(i, "@")) {
                val (annotation, next) = annotationAt(i) ?: break
                annotations += annotation
                i = next
            }
            if (!index.identifier(i) || code[i].text in MODIFIERS || code[i].text in TYPE_KEYWORDS) return start
            val nameIndex = i
            i++
            if (index.symbol(i, "(")) i = index.afterGroup(i)
            var end = i - 1
            if (index.symbol(i, "{") && index.match[i] > i) {
                end = index.match[i]
                i = end + 1
            }
            out += declaration(DeclarationKind.FIELD, code[nameIndex].text, nameIndex, start, end, annotations, parent)
            when {
                index.symbol(i, ",") -> i++
                index.symbol(i, ";") -> return i + 1
                else -> return i
            }
        }
        return i
    }

    private fun statementEnd(from: Int, to: Int): Int {
        var k = from
        while (k < to && !index.symbol(k, ";")) k = if (index.isOpener(k)) index.afterGroup(k) else k + 1
        return k.coerceAtMost(to - 1)
    }

    /**
     * The innermost statement that contains the first token on [line] in the body of [function], the way
     * IntelliJ finds the statement for `//noinspection`. The statement contains the parentheses, brackets
     * and array initializers around the token; it starts after the nearest `;`, `{` or `}` before them, or
     * after the condition of an `if`, `for` or `while`, an `else`, a `do`, or a `case` label.
     */
    fun statement(line: Int, function: SourceDeclaration): JavaStatement? {
        val open = function.bodyStart.takeIf { it >= 0 } ?: return null
        val close = index.match[open].takeIf { it > open } ?: return null
        val token = index.firstTokenOnLine(line, open + 1, close) ?: return null
        val start = statementStart(anchor(token, open), open)
        val comment = index.commentsBefore[start].lastOrNull()?.takeIf { it.kind == TokenKind.LINE_COMMENT }?.let(index::comment)
        val annotations = mutableListOf<SourceAnnotation>()
        var i = start
        while (i < close) {
            if (index.identifier(i, "final")) {
                i++
                continue
            }
            val (found, next) = annotationAt(i) ?: break
            annotations += found
            i = next
        }
        return JavaStatement(comment, annotations)
    }

    /** [token], or the outermost group around it inside its block: statements don't start inside groups. */
    private fun anchor(token: Int, open: Int): Int {
        var anchor = token
        if (isCloser(token) && index.match[token] in open + 1 until token) anchor = index.match[token]
        var j = anchor - 1
        while (j > open) {
            when {
                isCloser(j) && index.match[j] in open + 1 until j -> j = index.match[j] - 1
                index.symbol(j, "(") || index.symbol(j, "[") || (index.symbol(j, "{") && isInitializer(j)) -> {
                    anchor = j
                    j--
                }
                index.symbol(j, "{") -> break
                else -> j--
            }
        }
        return anchor
    }

    private fun statementStart(anchor: Int, open: Int): Int {
        var start = open + 1
        var j = anchor - 1
        while (j > open) {
            if (index.symbol(j, ";") || index.symbol(j, "{") || index.symbol(j, "}")) {
                start = j + 1
                break
            }
            if (index.symbol(j, ")") && index.match[j] in open + 1 until j) {
                val opening = index.match[j]
                if (index.identifier(opening - 1) && code[opening - 1].text in CONTROL_HEADS) {
                    start = j + 1
                    break
                }
                j = opening - 1
                continue
            }
            if (isCloser(j) && index.match[j] in open + 1 until j) {
                j = index.match[j] - 1
                continue
            }
            if (index.identifier(j) && code[j].text in BRANCH_KEYWORDS) {
                start = j + 1
                break
            }
            j--
        }
        // Switch labels: the statement starts after `case X:`, `case X ->` or `default:`
        while (start < anchor && (index.identifier(start, "case") || index.identifier(start, "default"))) {
            var k = start + 1
            var labelEnd = -1
            while (k < anchor) {
                if (index.symbol(k, ":")) {
                    labelEnd = k + 1
                    break
                }
                if (index.symbol(k, "-") && index.symbol(k + 1, ">") && code[k].end == code[k + 1].start) {
                    labelEnd = k + 2
                    break
                }
                k = index.afterGroup(k)
            }
            if (labelEnd < 0) break
            start = labelEnd
        }
        return start
    }

    private fun isCloser(k: Int): Boolean = index.symbol(k, ")") || index.symbol(k, "]") || index.symbol(k, "}")

    /** An array initializer: `= {`, `[] {`, or `{` nested in another initializer. */
    private fun isInitializer(k: Int): Boolean =
        index.symbol(k - 1, "=") || index.symbol(k - 1, "]") ||
            ((index.symbol(k - 1, "{") || index.symbol(k - 1, ",")) && enclosingOpener(k)?.let { index.symbol(it, "{") && isInitializer(it) } == true)

    private fun enclosingOpener(k: Int): Int? {
        var j = k - 1
        while (j >= 0) {
            if (isCloser(j) && index.match[j] in 0 until j) {
                j = index.match[j] - 1
                continue
            }
            if (index.isOpener(j)) return j
            j--
        }
        return null
    }

    private companion object {
        val MODIFIERS = setOf(
            "public", "protected", "private", "static", "final", "abstract", "native", "synchronized",
            "transient", "volatile", "strictfp", "default", "sealed",
        )
        val TYPE_KEYWORDS = setOf("class", "interface", "enum", "record")
        val CONTROL_HEADS = setOf("if", "for", "while")
        val BRANCH_KEYWORDS = setOf("else", "do")
    }
}

internal class KotlinOutlineBuilder(index: TokenIndex) : OutlineBuilder(index) {
    private val imports = mutableListOf<String>()
    private val fileAnnotations = mutableListOf<SourceAnnotation>()

    private var packageName = ""

    fun build(): SourceOutline {
        val top = mutableListOf<SourceDeclaration>()
        members(0, code.size, null, top, enumBody = false)
        return SourceOutline(SourceLanguage.KOTLIN, packageName, top, fileAnnotations, imports, index)
    }

    private fun members(from: Int, to: Int, parent: SourceDeclaration?, out: MutableList<SourceDeclaration>, enumBody: Boolean) {
        var i = if (enumBody) enumEntries(from, to, parent, out) else from
        while (i < to) {
            if (index.symbol(i, ";") || index.symbol(i, ",")) {
                i++
                continue
            }
            if (parent == null && (index.identifier(i, "package") || index.identifier(i, "import"))) {
                val end = qualifiedNameEnd(i + 1, to)
                val name = (i + 1 until end).joinToString("") { code[it].text }
                if (index.identifier(i, "import")) imports += name else packageName = name
                i = if (index.identifier(end, "as")) end + 2 else end
                continue
            }
            val start = i
            val annotations = mutableListOf<SourceAnnotation>()
            val modifiers = mutableSetOf<String>()
            while (i < to) {
                if (index.symbol(i, "@")) {
                    val (found, next) = annotationAt(i) ?: break
                    found.partition { it.useSiteTarget == "file" }.let { (file, other) ->
                        fileAnnotations += file
                        annotations += other
                    }
                    i = next
                    continue
                }
                if (isModifier(i)) {
                    modifiers += code[i].text
                    i++
                    continue
                }
                break
            }
            if (i >= to) break
            i = when {
                index.identifier(i, "class") || index.identifier(i, "interface") -> type(start, i, to, parent, out, annotations, modifiers)
                index.identifier(i, "fun") && index.identifier(i + 1, "interface") -> type(start, i + 1, to, parent, out, annotations, modifiers)
                index.identifier(i, "object") -> type(start, i, to, parent, out, annotations, modifiers)
                index.identifier(i, "fun") -> function(start, i, to, parent, out, annotations)
                index.identifier(i, "val") || index.identifier(i, "var") -> property(start, i, to, parent, out, annotations)
                index.identifier(i, "constructor") -> constructor(start, i, to, parent, out, annotations)
                index.identifier(i, "init") && index.symbol(i + 1, "{") -> index.afterGroup(i + 1)
                index.identifier(i, "typealias") -> declarationEnd(i, to) + 1
                index.isOpener(i) -> index.afterGroup(i)
                else -> i + 1
            }
        }
    }

    /** A soft keyword is a modifier only when a declaration follows, so `data` can still be a name. */
    private fun isModifier(k: Int): Boolean =
        index.identifier(k) && code[k].text in MODIFIERS && (index.identifier(k + 1) || index.symbol(k + 1, "@"))

    private fun type(
        start: Int, keyword: Int, to: Int, parent: SourceDeclaration?, out: MutableList<SourceDeclaration>,
        annotations: List<SourceAnnotation>, modifiers: Set<String>,
    ): Int {
        val isObject = index.identifier(keyword, "object")
        var i = keyword + 1
        val named = index.identifier(i) && !(isObject && code[i].text == "by")
        val name = when {
            named -> code[i].text
            isObject && "companion" in modifiers -> "Companion"
            else -> return i
        }
        val nameIndex = if (named) i else keyword
        if (named) i++
        if (index.symbol(i, "<")) i = index.skipAngles(i).takeIf { it > 0 } ?: (i + 1)
        // Primary constructor: annotations, visibility, 'constructor', then the parameters
        var k = i
        while (index.symbol(k, "@")) k = annotationAt(k)?.second ?: (k + 1)
        while (index.identifier(k) && code[k].text in VISIBILITY) k++
        if (index.identifier(k, "constructor")) k++
        val parameters = if (!isObject && index.symbol(k, "(") && index.match[k] > k) k else -1
        var j = if (parameters >= 0) index.match[parameters] + 1 else i
        var open = -1
        while (j < to) {
            if (index.symbol(j, "{")) {
                open = j
                break
            }
            if (startsDeclaration(j)) break
            j = when {
                index.isOpener(j) -> index.afterGroup(j)
                index.symbol(j, "<") -> index.skipAngles(j).takeIf { it > 0 } ?: (j + 1)
                else -> j + 1
            }
        }
        val close = if (open >= 0) index.match[open].takeIf { it > open } ?: (to - 1) else (j - 1).coerceAtLeast(nameIndex)
        val declaration = declaration(DeclarationKind.TYPE, name, nameIndex, start, close, annotations, parent)
        declaration.isCompanion = isObject && "companion" in modifiers
        out += declaration
        if (parameters >= 0) constructorProperties(parameters, declaration)
        if (open >= 0) members(open + 1, close, declaration, declaration.mutableChildren, enumBody = "enum" in modifiers)
        return close + 1
    }

    /** `val` and `var` parameters of a primary constructor are properties. */
    private fun constructorProperties(open: Int, type: SourceDeclaration) {
        val close = index.match[open]
        var segment = open + 1
        var k = open + 1
        while (k <= close) {
            if (k == close || index.symbol(k, ",")) {
                var i = segment
                val annotations = mutableListOf<SourceAnnotation>()
                while (i < k) {
                    if (index.symbol(i, "@")) {
                        val (annotation, next) = annotationAt(i) ?: break
                        annotations += annotation
                        i = next
                        continue
                    }
                    if (index.identifier(i) && code[i].text in MODIFIERS && !index.symbol(i + 1, ":")) {
                        i++
                        continue
                    }
                    break
                }
                if ((index.identifier(i, "val") || index.identifier(i, "var")) && index.identifier(i + 1) && i + 1 < k) {
                    type.mutableChildren += declaration(DeclarationKind.FIELD, code[i + 1].text, i + 1, segment, k - 1, annotations, type)
                }
                segment = k + 1
                k++
                continue
            }
            k = when {
                index.isOpener(k) -> index.afterGroup(k)
                index.symbol(k, "<") -> index.skipAngles(k).takeIf { it > 0 } ?: (k + 1)
                else -> k + 1
            }
        }
    }

    private fun function(
        start: Int, keyword: Int, to: Int, parent: SourceDeclaration?, out: MutableList<SourceDeclaration>,
        annotations: List<SourceAnnotation>,
    ): Int {
        var j = keyword + 1
        while (j < to && !index.symbol(j, "(")) {
            if (index.symbol(j, "{") || index.symbol(j, "=") || (j > keyword + 1 && startsDeclaration(j))) break
            j = if (index.symbol(j, "<")) index.skipAngles(j).takeIf { it > 0 } ?: (j + 1) else j + 1
        }
        if (!index.symbol(j, "(") || !index.identifier(j - 1) || index.match[j] <= j) return declarationEnd(keyword, to) + 1
        val nameIndex = j - 1
        var k = index.match[j] + 1
        var body = -1
        var end = -1
        while (k < to) {
            if (index.symbol(k, "{")) {
                body = k
                end = index.match[k].takeIf { it > k } ?: (to - 1)
                break
            }
            if (index.symbol(k, "=")) {
                end = declarationEnd(k, to)
                break
            }
            if (startsDeclaration(k)) {
                end = k - 1
                break
            }
            k = when {
                index.isOpener(k) -> index.afterGroup(k)
                index.symbol(k, "<") -> index.skipAngles(k).takeIf { it > 0 } ?: (k + 1)
                else -> k + 1
            }
        }
        if (end < 0) end = to - 1
        out += declaration(DeclarationKind.FUNCTION, code[nameIndex].text, nameIndex, start, end, annotations, parent, index.parameterCount(j), body)
        return end + 1
    }

    private fun property(
        start: Int, keyword: Int, to: Int, parent: SourceDeclaration?, out: MutableList<SourceDeclaration>,
        annotations: List<SourceAnnotation>,
    ): Int {
        var j = keyword + 1
        if (index.symbol(j, "<")) j = index.skipAngles(j).takeIf { it > 0 } ?: (j + 1)
        var nameIndex = -1
        // The name is the last identifier of an optional receiver: val Foo<T>.bar
        while (j < to) {
            if (index.identifier(j)) {
                nameIndex = j
                j++
                if (index.symbol(j, "<")) j = index.skipAngles(j).takeIf { it > 0 } ?: j
                if (index.symbol(j, ".")) {
                    j++
                    continue
                }
            }
            break
        }
        val end = declarationEnd(keyword, to)
        if (nameIndex >= 0) out += declaration(DeclarationKind.FIELD, code[nameIndex].text, nameIndex, start, end, annotations, parent)
        return end + 1
    }

    private fun constructor(
        start: Int, keyword: Int, to: Int, parent: SourceDeclaration?, out: MutableList<SourceDeclaration>,
        annotations: List<SourceAnnotation>,
    ): Int {
        val open = keyword + 1
        if (!index.symbol(open, "(") || index.match[open] <= open) return keyword + 1
        var k = index.match[open] + 1
        var body = -1
        var end = -1
        while (k < to) {
            if (index.symbol(k, "{")) {
                body = k
                end = index.match[k].takeIf { it > k } ?: (to - 1)
                break
            }
            if (startsDeclaration(k)) {
                end = k - 1
                break
            }
            k = index.afterGroup(k)
        }
        if (end < 0) end = to - 1
        out += declaration(DeclarationKind.CONSTRUCTOR, parent?.name ?: "constructor", keyword, start, end, annotations, parent, index.parameterCount(open), body)
        return end + 1
    }

    private fun enumEntries(from: Int, to: Int, parent: SourceDeclaration?, out: MutableList<SourceDeclaration>): Int {
        var i = from
        while (i < to) {
            if (index.symbol(i, ";")) return i + 1
            if (index.symbol(i, ",")) {
                i++
                continue
            }
            val start = i
            val annotations = mutableListOf<SourceAnnotation>()
            while (index.symbol(i, "@")) {
                val (annotation, next) = annotationAt(i) ?: break
                annotations += annotation
                i = next
            }
            if (!index.identifier(i) || code[i].text in MODIFIERS || code[i].text in DECLARATION_KEYWORDS) return start
            val nameIndex = i
            i++
            if (index.symbol(i, "(")) i = index.afterGroup(i)
            var end = i - 1
            if (index.symbol(i, "{") && index.match[i] > i) {
                end = index.match[i]
                i = end + 1
            }
            out += declaration(DeclarationKind.FIELD, code[nameIndex].text, nameIndex, start, end, annotations, parent)
        }
        return i
    }

    /**
     * The last token of a declaration without a block body (a property, an expression body, a type
     * alias): before the next line that starts a declaration, or at a `;`.
     */
    private fun declarationEnd(from: Int, to: Int): Int {
        var k = from + 1
        while (k < to) {
            if (index.symbol(k, ";")) return k
            if (startsDeclaration(k)) return k - 1
            k = index.afterGroup(k)
        }
        return to - 1
    }

    /** A declaration starts at [k]: it begins a line that doesn't continue the previous one. */
    private fun startsDeclaration(k: Int): Boolean {
        if (!index.firstOnLine(k) || continuesOnNextLine(k - 1)) return false
        // Annotations and modifiers of an accessor (`private set`, `@JvmName("x") get()`) don't start one
        var i = k
        while (true) {
            i = when {
                index.symbol(i, "@") -> annotationAt(i)?.second ?: return false
                isModifier(i) -> i + 1
                else -> break
            }
        }
        return index.identifier(i) && code[i].text in DECLARATION_KEYWORDS
    }

    /** An expression goes on after token [k], e.g. `fun f() =` followed by `object : Runnable {` on the next line. */
    private fun continuesOnNextLine(k: Int): Boolean = when {
        k < 0 -> false
        index.symbol(k, ">") -> index.symbol(k - 1, "-") && code[k - 1].end == code[k].start
        code[k].kind == TokenKind.SYMBOL -> code[k].text in CONTINUATION_SYMBOLS
        else -> index.identifier(k) && code[k].text in CONTINUATION_KEYWORDS
    }

    private fun qualifiedNameEnd(from: Int, to: Int): Int {
        var k = from
        while (k < to && (index.identifier(k) || index.symbol(k, ".") || index.symbol(k, "*"))) {
            if (index.identifier(k) && k > from && !index.symbol(k - 1, ".")) break
            k++
        }
        return k
    }

    private companion object {
        val MODIFIERS = setOf(
            "public", "private", "protected", "internal", "open", "final", "abstract", "sealed", "override",
            "lateinit", "const", "data", "inline", "value", "enum", "annotation", "inner", "companion", "external",
            "tailrec", "operator", "infix", "suspend", "actual", "expect", "crossinline", "noinline", "vararg", "reified",
        )
        val VISIBILITY = setOf("public", "private", "protected", "internal")
        val DECLARATION_KEYWORDS = setOf("class", "interface", "object", "fun", "val", "var", "constructor", "init", "typealias")
        val CONTINUATION_SYMBOLS = setOf("=", "(", "[", ",", ".", ":", "&", "|", "+", "*", "/", "%")
        val CONTINUATION_KEYWORDS = setOf("return", "in", "is", "as", "else", "throw")
    }
}
