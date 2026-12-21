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

/**
 * The paths of the reports and the baseline: relative, with `/` separators. A report's path is relative to the
 * root project of the outermost build, a baseline's to the module's directory, which is relative to that root
 * too. Either may start with `..`: a source directory outside the module or the root project.
 */
internal object ReportPaths {

    private val WINDOWS_ABSOLUTE = Regex("^[A-Za-z]:[/\\\\]")

    /** True for a path written by an older version, which kept a file outside the module absolute. */
    fun isAbsolute(path: String): Boolean = path.startsWith("/") || WINDOWS_ABSOLUTE.containsMatchIn(path)

    /** [path] without `.` segments and with each `..` after a name removed with the name; leading `..` stay. */
    fun normalize(path: String): String {
        val segments = ArrayDeque<String>()
        for (segment in path.split('/')) {
            when {
                segment.isEmpty() || segment == "." -> {}
                segment == ".." && segments.isNotEmpty() && segments.last() != ".." -> segments.removeLast()
                else -> segments.addLast(segment)
            }
        }
        return segments.joinToString("/")
    }

    /**
     * [path] as seen from the directory [dir], both relative to one root; null if that can't be told, because
     * [dir] leaves the root where [path] doesn't (the name of the directory above the root isn't known).
     */
    fun relativize(dir: String, path: String): String? {
        val from = segments(dir)
        val to = segments(path)
        val common = from.zip(to).takeWhile { (a, b) -> a == b }.size
        val up = from.drop(common)
        if (".." in up) return null
        return (List(up.size) { ".." } + to.drop(common)).joinToString("/")
    }

    private fun segments(path: String): List<String> = normalize(path).split('/').filter { it.isNotEmpty() }
}
