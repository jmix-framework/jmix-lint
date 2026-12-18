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

package io.jmix.lint.core.bytecode

/**
 * The source map (JSR-45 SMAP) that the Kotlin compiler writes to the `SourceDebugExtension` attribute of a
 * class with inlined code. The bytecode of an inlined function gets line numbers past the end of the file:
 * the `Kotlin` stratum maps them to the lines of the inline function, in whatever file it is, and the
 * `KotlinDebug` stratum to the line of the call.
 */
internal class Smap private constructor(private val strata: Map<String, Stratum>) {

    /**
     * The line of [sourceFileName] for a line number of the bytecode: the line of the call for inlined
     * code, else the line itself if the map says it is one of the file; null if neither.
     */
    fun sourceLine(line: Int, sourceFileName: String?): Int? =
        strata[KOTLIN_DEBUG]?.inputLine(line, sourceFileName) ?: strata[KOTLIN]?.inputLine(line, sourceFileName)

    private class Stratum(val files: Map<Int, String>, val ranges: List<LineRange>) {
        fun inputLine(line: Int, sourceFileName: String?): Int? =
            ranges.firstOrNull { line in it.output && (sourceFileName == null || files[it.fileId] == sourceFileName) }?.inputLine(line)
    }

    /** `inputStart#fileId,repeat:outputStart,increment`: each input line maps to `increment` output lines. */
    private class LineRange(val inputStart: Int, val fileId: Int, repeat: Int, val outputStart: Int, val increment: Int) {
        val output = outputStart until outputStart + repeat * increment

        fun inputLine(line: Int): Int = inputStart + (line - outputStart) / increment
    }

    companion object {
        private const val KOTLIN = "Kotlin"
        private const val KOTLIN_DEBUG = "KotlinDebug"
        private val LINE = Regex("""(\d+)(?:#(\d+))?(?:,(\d+))?:(\d+)(?:,(\d+))?""")
        private val FILE = Regex("""(?:\+\s+)?(\d+)\s+(.+)""")

        /** The map; null if the text isn't an SMAP. */
        fun parse(text: String): Smap? {
            val lines = text.lines().map(String::trim)
            if (lines.firstOrNull() != "SMAP") return null
            val strata = HashMap<String, Stratum>()
            var name: String? = null
            var section = ' '
            var files = HashMap<Int, String>()
            var ranges = ArrayList<LineRange>()
            var fileId = 0
            var skipPath = false
            fun endStratum() {
                name?.let { strata[it] = Stratum(files, ranges) }
                name = null
            }
            for (line in lines.drop(1)) {
                when {
                    line.startsWith("*S ") -> {
                        endStratum()
                        name = line.substring(3).trim()
                        files = HashMap()
                        ranges = ArrayList()
                        fileId = 0
                        section = ' '
                    }
                    line == "*F" -> section = 'F'
                    line == "*L" -> section = 'L'
                    line == "*E" -> endStratum()
                    line.startsWith("*") -> section = ' '
                    name == null || line.isEmpty() -> Unit
                    section == 'F' -> {
                        if (skipPath) {
                            skipPath = false
                        } else {
                            val match = FILE.matchEntire(line) ?: continue
                            files[match.groupValues[1].toInt()] = match.groupValues[2].trim()
                            // "+ id name" is followed by the file's path
                            skipPath = line.startsWith("+")
                        }
                    }
                    section == 'L' -> {
                        val match = LINE.matchEntire(line) ?: continue
                        val (inputStart, id, repeat, outputStart, increment) = match.destructured
                        if (id.isNotEmpty()) fileId = id.toInt()
                        ranges += LineRange(
                            inputStart.toInt(),
                            fileId,
                            repeat.ifEmpty { "1" }.toInt(),
                            outputStart.toInt(),
                            increment.ifEmpty { "1" }.toInt(),
                        )
                    }
                }
            }
            endStratum()
            return Smap(strata)
        }
    }
}
