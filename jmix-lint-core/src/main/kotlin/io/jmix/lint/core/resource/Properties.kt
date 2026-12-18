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

package io.jmix.lint.core.resource

import java.nio.charset.StandardCharsets
import java.nio.file.Files

/**
 * @property leadingComments comments before the first property, or all comments of a file without properties
 */
class PropertiesDocument(val file: ResourceFile, val entries: List<PropertyEntry>, val leadingComments: List<String>) {
    val keys: Set<String> by lazy { entries.map { it.key }.toSet() }

    /** The property whose lines include [line]. */
    fun entryAt(line: Int): PropertyEntry? = entries.firstOrNull { line in it.line..it.endLine }
}

/**
 * A property with the position of its key.
 *
 * @property endLine last line, continuation lines included
 * @property precedingComments comment lines, with `#` or `!`, between the previous property and this one
 */
class PropertyEntry(
    val key: String,
    val value: String,
    val line: Int,
    val column: Int = 1,
    val endLine: Int = line,
    val precedingComments: List<String> = emptyList(),
)

internal class ParsedProperties(val entries: List<PropertyEntry>, val leadingComments: List<String>)

/** Reads `.properties` files the way `java.util.Properties` does, keeping line numbers. Jmix message files are UTF-8. */
internal object PropertiesParser {

    fun parse(file: ResourceFile): PropertiesDocument {
        val text = try {
            String(Files.readAllBytes(file.path), StandardCharsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
        val parsed = read(text)
        return PropertiesDocument(file, parsed.entries, parsed.leadingComments)
    }

    fun parse(text: String): List<PropertyEntry> = read(text).entries

    fun read(text: String): ParsedProperties {
        val lines = text.removePrefix("\uFEFF").lines()
        val result = mutableListOf<PropertyEntry>()
        var comments = mutableListOf<String>()
        var leadingComments: List<String>? = null
        var index = 0
        while (index < lines.size) {
            val startLine = index + 1
            val column = lines[index].length - lines[index].trimStart().length + 1
            var logical = lines[index].trimStart()
            index++
            if (logical.isEmpty()) continue
            if (logical.startsWith("#") || logical.startsWith("!")) {
                comments += logical
                continue
            }
            while (endsWithContinuation(logical) && index < lines.size) {
                logical = logical.dropLast(1) + lines[index].trimStart()
                index++
            }
            if (endsWithContinuation(logical)) logical = logical.dropLast(1)
            val (key, value) = split(logical)
            if (leadingComments == null) leadingComments = comments
            result += PropertyEntry(unescape(key), unescape(value), startLine, column, index, comments)
            comments = mutableListOf()
        }
        return ParsedProperties(result, leadingComments ?: comments)
    }

    private fun endsWithContinuation(line: String): Boolean = line.takeLastWhile { it == '\\' }.length % 2 == 1

    private fun split(line: String): Pair<String, String> {
        var index = 0
        while (index < line.length) {
            val char = line[index]
            if (char == '\\') {
                index += 2
                continue
            }
            if (char == '=' || char == ':' || char.isWhitespace()) break
            index++
        }
        val key = line.substring(0, index.coerceAtMost(line.length))
        var valueStart = index
        while (valueStart < line.length && line[valueStart].isWhitespace()) valueStart++
        if (valueStart < line.length && (line[valueStart] == '=' || line[valueStart] == ':')) valueStart++
        while (valueStart < line.length && line[valueStart].isWhitespace()) valueStart++
        return key to line.substring(valueStart.coerceAtMost(line.length))
    }

    private fun unescape(value: String): String {
        if ('\\' !in value) return value
        val result = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index++]
            if (char != '\\' || index >= value.length) {
                result.append(char)
                continue
            }
            when (val escaped = value[index++]) {
                't' -> result.append('\t')
                'n' -> result.append('\n')
                'r' -> result.append('\r')
                'f' -> result.append('\u000c')
                'u' -> {
                    val hex = value.substring(index, (index + 4).coerceAtMost(value.length))
                    val code = hex.toIntOrNull(16)
                    if (hex.length == 4 && code != null) {
                        result.append(code.toChar())
                        index += 4
                    } else {
                        result.append('u')
                    }
                }
                else -> result.append(escaped)
            }
        }
        return result.toString()
    }
}
