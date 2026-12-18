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

package io.jmix.lint.core.report

/**
 * Minimal pretty-printing JSON writer. Supports maps, collections, strings, booleans, integers and
 * null; map entries with null values are left out. Avoids a JSON library on the user's build classpath.
 */
internal object Json {

    fun write(value: Any?): String = StringBuilder().also { append(it, value, 0) }.append('\n').toString()

    private fun append(sb: StringBuilder, value: Any?, indent: Int) {
        when (value) {
            null -> sb.append("null")
            is String -> appendString(sb, value)
            is Boolean, is Int, is Long -> sb.append(value.toString())
            is Map<*, *> -> appendMap(sb, value, indent)
            is Collection<*> -> appendCollection(sb, value, indent)
            else -> throw IllegalArgumentException("Unsupported JSON value type: ${value.javaClass.name}")
        }
    }

    private fun appendMap(sb: StringBuilder, map: Map<*, *>, indent: Int) {
        val entries = map.entries.filter { it.value != null }
        if (entries.isEmpty()) {
            sb.append("{}")
            return
        }
        sb.append("{\n")
        entries.forEachIndexed { index, entry ->
            pad(sb, indent + 1)
            appendString(sb, entry.key.toString())
            sb.append(": ")
            append(sb, entry.value, indent + 1)
            if (index < entries.size - 1) sb.append(',')
            sb.append('\n')
        }
        pad(sb, indent)
        sb.append('}')
    }

    private fun appendCollection(sb: StringBuilder, items: Collection<*>, indent: Int) {
        if (items.isEmpty()) {
            sb.append("[]")
            return
        }
        sb.append("[\n")
        items.forEachIndexed { index, item ->
            pad(sb, indent + 1)
            append(sb, item, indent + 1)
            if (index < items.size - 1) sb.append(',')
            sb.append('\n')
        }
        pad(sb, indent)
        sb.append(']')
    }

    private fun appendString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (ch < ' ') sb.append(String.format("\\u%04x", ch.code)) else sb.append(ch)
            }
        }
        sb.append('"')
    }

    private fun pad(sb: StringBuilder, indent: Int) {
        repeat(indent) { sb.append("  ") }
    }
}
