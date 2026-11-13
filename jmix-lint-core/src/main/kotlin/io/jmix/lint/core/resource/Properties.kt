package io.jmix.lint.core.resource

import java.nio.charset.StandardCharsets
import java.nio.file.Files

class PropertiesDocument(val file: ResourceFile, val entries: List<PropertyEntry>) {
    val keys: Set<String> by lazy { entries.map { it.key }.toSet() }
}

/** A property with the line where it starts. */
class PropertyEntry(val key: String, val value: String, val line: Int)

/** Reads `.properties` files the way `java.util.Properties` does, keeping line numbers. Jmix message files are UTF-8. */
internal object PropertiesParser {

    fun parse(file: ResourceFile): PropertiesDocument {
        val text = try {
            String(Files.readAllBytes(file.path), StandardCharsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
        return PropertiesDocument(file, parse(text))
    }

    fun parse(text: String): List<PropertyEntry> {
        val lines = text.lines()
        val result = mutableListOf<PropertyEntry>()
        var index = 0
        while (index < lines.size) {
            val startLine = index + 1
            var logical = lines[index].trimStart()
            index++
            if (logical.isEmpty() || logical.startsWith("#") || logical.startsWith("!")) continue
            while (endsWithContinuation(logical) && index < lines.size) {
                logical = logical.dropLast(1) + lines[index].trimStart()
                index++
            }
            if (endsWithContinuation(logical)) logical = logical.dropLast(1)
            val (key, value) = split(logical)
            result += PropertyEntry(unescape(key), unescape(value), startLine)
        }
        return result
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
