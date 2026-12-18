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

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class HintsTest {

    @Test
    fun `lists up to ten values in full, sorted, with a close one first`() {
        assertEquals(
            "Did you mean `validator`? Valid subjects: `itemLabelGenerator`, `validator`.",
            Hints.alternatives("validators", listOf("validator", "itemLabelGenerator"), "subjects"),
        )
        assertEquals("Valid ids: `a1`, `b2`.", Hints.alternatives("zzzz", listOf("b2", "a1", "a1", ""), "ids"))
    }

    @Test
    fun `narrows more than ten values to the three nearest, those that overlap first`() {
        val columns = (1..10).map { "COLUMN_$it" } + "DELIVERY_LAT"

        assertEquals(
            "Nearest of the 11 columns: `DELIVERY_LAT`, `COLUMN_1`, `COLUMN_2`.",
            Hints.alternatives("LAT", columns, "columns"),
        )
        assertEquals(
            "Did you mean `COLUMN_7`? Nearest of the 11 columns: `COLUMN_7`, `COLUMN_1`, `COLUMN_2`.",
            Hints.alternatives("column_7", columns, "columns"),
        )
    }

    @Test
    fun `lists the value that it asks about first, before those that overlap`() {
        // `LTA` is one edit from `LAT`, but doesn't overlap it, as three other columns do
        val columns = (1..10).map { "COLUMN_$it" } + listOf("DELIVERY_LAT", "PICKUP_LAT", "RETURN_LAT", "LTA")

        assertEquals(
            "Did you mean `LTA`? Nearest of the 14 columns: `LTA`, `PICKUP_LAT`, `RETURN_LAT`.",
            Hints.alternatives("LAT", columns, "columns"),
        )
    }

    @Test
    fun `a value is close within one edit in three characters, letter case aside`() {
        assertEquals("Did you mean `saveBtn`? Valid ids: `saveBtn`.", Hints.alternatives("SaveBtn", listOf("saveBtn"), "ids"))
        assertEquals("Did you mean `saveBtn`? Valid ids: `saveBtn`.", Hints.alternatives("svaeBtn", listOf("saveBtn"), "ids"))
        assertEquals("Valid ids: `saveBtn`.", Hints.alternatives("closeBtn", listOf("saveBtn"), "ids"))
    }

    @Test
    fun `no candidates, no hint`() {
        assertNull(Hints.alternatives("x", emptyList(), "ids"))
    }

    @Test
    fun `edit distance counts a transposition as one edit`() {
        assertEquals(1, Hints.distance("ab", "ba"))
        assertEquals(3, Hints.distance("kitten", "sitting"))
        assertEquals(0, Hints.distance("Name", "nAME"))
    }

    @Test
    fun `class names as written in source`() {
        assertEquals("com.vaadin.flow.component.formlayout.FormLayout.FormItem", Hints.className("com.vaadin.flow.component.formlayout.FormLayout\$FormItem"))
    }
}
