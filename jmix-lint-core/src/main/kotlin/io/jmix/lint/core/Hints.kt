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
 * What a rule reports: a message, as Studio's inspection gives it, a hint ([Finding.hint]) and a severity, when it
 * isn't the rule's default one.
 */
internal data class Problem(val message: String, val hint: String? = null, val severity: Severity? = null)

/**
 * Builds the hints of findings ([Finding.hint]): what a fix needs that Studio's message doesn't say, such as the
 * values that are valid where an unknown one was written.
 */
object Hints {
    /** Up to this many valid values are listed in full; more are narrowed to the nearest ones. */
    const val LIST_ALL = 10

    private const val NEAREST = 3

    /** A class name as written in Java and Kotlin source: a nested class with a dot. */
    fun className(binaryName: String): String = binaryName.replace('$', '.')

    /**
     * The values that [value] could have been: all of [candidates] if there are at most [LIST_ALL], else the
     * [NEAREST] ones and how many there are: the close one, if any, then those that contain [value] or that it
     * contains, as `LAT` and `DELIVERY_LAT`, then by edit distance. Starts with "Did you mean" when one is close: at
     * most one edit in three characters, letter case aside. The close one is listed first so that the list never leaves
     * out what "Did you mean" names.
     *
     * @param what the kind of the values in the plural, e.g. `subjects`
     * @return null if there are no candidates
     */
    fun alternatives(value: String, candidates: Collection<String>, what: String): String? {
        val distinct = candidates.filter { it.isNotEmpty() }.distinct()
        if (distinct.isEmpty()) return null
        val byDistance = distinct.map { it to distance(value, it) }
            .sortedWith(compareBy({ it.second }, { it.first }))
        val close = byDistance.first().takeIf { it.second <= maxOf(1, value.length / 3) }?.first
        val listed = if (distinct.size <= LIST_ALL) {
            "Valid $what: ${distinct.sorted().joinToString(", ") { "`$it`" }}."
        } else {
            val others = byDistance.map { it.first }.filter { it != close }
                .sortedBy { candidate -> if (overlaps(value, candidate)) 0 else 1 }
            val nearest = (listOfNotNull(close) + others).take(NEAREST)
            "Nearest of the ${distinct.size} $what: ${nearest.joinToString(", ") { "`$it`" }}."
        }
        return listOfNotNull(close?.let { "Did you mean `$it`?" }, listed).joinToString(" ")
    }

    /** One contains the other, letter case aside; at least three characters, so that `id` doesn't match everything. */
    private fun overlaps(value: String, candidate: String): Boolean {
        val v = value.lowercase()
        val c = candidate.lowercase()
        return (v.length >= 3 && v in c) || (c.length >= 3 && c in v)
    }

    /** Edit distance with transpositions (optimal string alignment), letter case aside. */
    internal fun distance(a: String, b: String): Int {
        val s = a.lowercase()
        val t = b.lowercase()
        val d = Array(s.length + 1) { IntArray(t.length + 1) }
        for (i in 0..s.length) d[i][0] = i
        for (j in 0..t.length) d[0][j] = j
        for (i in 1..s.length) {
            for (j in 1..t.length) {
                val cost = if (s[i - 1] == t[j - 1]) 0 else 1
                d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && s[i - 1] == t[j - 2] && s[i - 2] == t[j - 1]) {
                    d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
                }
            }
        }
        return d[s.length][t.length]
    }
}
