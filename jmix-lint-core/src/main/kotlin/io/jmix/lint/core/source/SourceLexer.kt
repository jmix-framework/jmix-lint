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

import java.nio.file.Path

enum class SourceLanguage {
    JAVA,
    KOTLIN;

    companion object {
        fun of(path: Path): SourceLanguage? = when {
            path.fileName.toString().endsWith(".java") -> JAVA
            path.fileName.toString().endsWith(".kt") -> KOTLIN
            else -> null
        }
    }
}

internal enum class TokenKind { IDENTIFIER, STRING, CHAR, NUMBER, SYMBOL, LINE_COMMENT, BLOCK_COMMENT, DOC_COMMENT }

/** A token of Java or Kotlin source; [start] and [end] are offsets in the text. */
internal class Token(val kind: TokenKind, val text: String, val start: Int, val end: Int) {

    val isComment: Boolean
        get() = kind == TokenKind.LINE_COMMENT || kind == TokenKind.BLOCK_COMMENT || kind == TokenKind.DOC_COMMENT

    /** The value of a string literal without templates, e.g. `JmixInstanceName` for `"JmixInstanceName"`. */
    fun stringValue(): String? {
        if (kind != TokenKind.STRING) return null
        val literal = text.trimStart('$')
        if (literal.startsWith("\"\"\"")) return literal.removePrefix("\"\"\"").removeSuffix("\"\"\"")
        return unescape(literal.removePrefix("\"").removeSuffix("\""))
    }

    override fun toString(): String = "$kind($text)"

    private fun unescape(value: String): String {
        if ('\\' !in value) return value
        val result = StringBuilder()
        var index = 0
        while (index < value.length) {
            val char = value[index++]
            if (char != '\\' || index >= value.length) {
                result.append(char)
                continue
            }
            when (val escaped = value[index++]) {
                'n' -> result.append('\n')
                't' -> result.append('\t')
                'r' -> result.append('\r')
                'b' -> result.append('\b')
                'u' -> {
                    val code = value.substring(index, (index + 4).coerceAtMost(value.length)).toIntOrNull(16)
                    if (code != null) {
                        result.append(code.toChar())
                        index += 4
                    }
                }
                else -> result.append(escaped)
            }
        }
        return result.toString()
    }
}

/** Lines and columns (both 1-based) of offsets in a text. */
internal class LineMap(text: String) {
    private val starts: IntArray = buildList {
        add(0)
        text.forEachIndexed { index, char -> if (char == '\n') add(index + 1) }
    }.toIntArray()

    val lineCount: Int
        get() = starts.size

    fun line(offset: Int): Int {
        val index = starts.binarySearch(offset)
        return if (index >= 0) index + 1 else -index - 1
    }

    fun column(offset: Int): Int = offset - starts[line(offset) - 1] + 1

    fun lineStart(line: Int): Int = starts[(line - 1).coerceIn(0, starts.size - 1)]
}

/**
 * Splits Java or Kotlin source into tokens, comments included. It knows only what is needed to find
 * declarations reliably: comments (nested in Kotlin), strings (Java text blocks, Kotlin raw strings,
 * `${...}` templates and multi-dollar strings), character literals and identifiers. Everything else is
 * a one-character symbol. Malformed input never fails: an unterminated construct runs to the end.
 */
internal class SourceLexer(private val text: String, private val language: SourceLanguage) {

    private val kotlin = language == SourceLanguage.KOTLIN
    private var position = 0
    private val tokens = mutableListOf<Token>()

    fun tokenize(): List<Token> {
        while (position < text.length) {
            val char = text[position]
            val start = position
            when {
                char.isWhitespace() -> position++
                char == '/' && at(position + 1) == '/' -> add(TokenKind.LINE_COMMENT, start, lineEnd(position))
                char == '/' && at(position + 1) == '*' -> {
                    val end = blockCommentEnd(position)
                    val doc = text.startsWith("/**", start) && !text.startsWith("/**/", start)
                    add(if (doc) TokenKind.DOC_COMMENT else TokenKind.BLOCK_COMMENT, start, end)
                }
                char == '"' -> add(TokenKind.STRING, start, stringEnd(position, dollars = 1))
                kotlin && char == '$' && dollarStringStart(position) != null -> {
                    val quote = dollarStringStart(position)!!
                    add(TokenKind.STRING, start, stringEnd(quote, dollars = quote - position))
                }
                char == '\'' -> add(TokenKind.CHAR, start, charEnd(position))
                kotlin && char == '`' -> add(TokenKind.IDENTIFIER, start, backtickEnd(position), backtick = true)
                isIdentifierStart(char) -> add(TokenKind.IDENTIFIER, start, identifierEnd(position))
                char.isDigit() -> add(TokenKind.NUMBER, start, numberEnd(position))
                else -> add(TokenKind.SYMBOL, start, start + 1)
            }
        }
        return tokens
    }

    private fun add(kind: TokenKind, start: Int, end: Int, backtick: Boolean = false) {
        val tokenEnd = end.coerceIn(start + 1, text.length)
        val tokenText = text.substring(start, tokenEnd)
        tokens += Token(kind, if (backtick) tokenText.trim('`') else tokenText, start, tokenEnd)
        position = tokenEnd
    }

    private fun at(index: Int): Char? = text.getOrNull(index)

    private fun lineEnd(from: Int): Int = text.indexOf('\n', from).let { if (it < 0) text.length else it }

    private fun blockCommentEnd(from: Int): Int {
        if (!kotlin) return text.indexOf("*/", from + 2).let { if (it < 0) text.length else it + 2 }
        var depth = 0
        var index = from
        while (index < text.length) {
            when {
                text.startsWith("/*", index) -> { depth++; index += 2 }
                text.startsWith("*/", index) -> { depth--; index += 2; if (depth == 0) return index }
                else -> index++
            }
        }
        return text.length
    }

    /** Index of the opening quote of a Kotlin multi-dollar string such as `$$"..."`, if [from] starts one. */
    private fun dollarStringStart(from: Int): Int? {
        var index = from
        while (at(index) == '$') index++
        return if (at(index) == '"') index else null
    }

    /**
     * End of the string literal whose opening quote is at [quote]. In Kotlin, [dollars] dollar signs
     * followed by `{` start a template; templates may contain strings and braces of their own.
     */
    private fun stringEnd(quote: Int, dollars: Int): Int {
        val raw = text.startsWith("\"\"\"", quote)
        var index = quote + if (raw) 3 else 1
        while (index < text.length) {
            val char = text[index]
            if (raw && text.startsWith("\"\"\"", index)) {
                // Kotlin: the closing quotes are the last three of a run, as in """a""""
                var end = index
                while (at(end) == '"') end++
                return if (kotlin) end else index + 3
            }
            if (!raw && char == '"') return index + 1
            if (!raw && char == '\n') return index
            if (char == '\\' && (!raw || !kotlin)) {
                index += 2
                continue
            }
            if (kotlin && char == '$' && templateStart(index, dollars)) {
                index = templateEnd(index + dollars + 1)
                continue
            }
            index++
        }
        return text.length
    }

    private fun templateStart(index: Int, dollars: Int): Boolean {
        for (offset in 0 until dollars) if (at(index + offset) != '$') return false
        return at(index + dollars) == '{'
    }

    /** End of a `${...}` template whose content starts at [from]: after the matching `}`. */
    private fun templateEnd(from: Int): Int {
        var depth = 1
        var index = from
        while (index < text.length) {
            val char = text[index]
            when {
                char == '{' -> { depth++; index++ }
                char == '}' -> { depth--; index++; if (depth == 0) return index }
                char == '"' -> index = stringEnd(index, dollars = 1)
                char == '$' && dollarStringStart(index) != null -> {
                    val quote = dollarStringStart(index)!!
                    index = stringEnd(quote, dollars = quote - index)
                }
                char == '\'' -> index = charEnd(index)
                char == '/' && at(index + 1) == '/' -> index = lineEnd(index)
                char == '/' && at(index + 1) == '*' -> index = blockCommentEnd(index)
                else -> index++
            }
        }
        return text.length
    }

    private fun charEnd(from: Int): Int {
        var index = from + 1
        if (at(index) == '\\') {
            index += 2
        } else if (at(index) != null && at(index)!!.isHighSurrogate()) {
            index += 2
        } else {
            index++
        }
        // Escapes such as 'A' are longer than two characters.
        val limit = (from + 10).coerceAtMost(text.length)
        while (index < limit && at(index) != '\'' && at(index) != '\n') index++
        return if (at(index) == '\'') index + 1 else from + 1
    }

    private fun backtickEnd(from: Int): Int =
        text.indexOf('`', from + 1).let { if (it < 0 || text.substring(from, it).contains('\n')) from + 1 else it + 1 }

    private fun isIdentifierStart(char: Char): Boolean =
        if (kotlin) char.isLetter() || char == '_' else Character.isJavaIdentifierStart(char)

    private fun identifierEnd(from: Int): Int {
        var index = from + 1
        while (index < text.length) {
            val char = text[index]
            val part = if (kotlin) char.isLetterOrDigit() || char == '_' else Character.isJavaIdentifierPart(char)
            if (!part) break
            index++
        }
        return index
    }

    private fun numberEnd(from: Int): Int {
        var index = from + 1
        while (index < text.length) {
            val char = text[index]
            if (char.isLetterOrDigit() || char == '_' || (char == '.' && at(index + 1)?.isDigit() == true)) index++ else break
        }
        return index
    }
}
