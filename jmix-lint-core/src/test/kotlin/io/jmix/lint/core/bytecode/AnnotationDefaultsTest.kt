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

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Path

/** The defaults of annotation members, which class files keep with the annotation's declaration only. */
class AnnotationDefaultsTest {

    // The Java test sources, the stubs of the UI kits among them, are compiled to their own directory
    private val javaClassesDir: Path = Path.of(
        Class.forName("io.jmix.flowui.kit.meta.StudioActionsGroup").protectionDomain.codeSource.location.toURI(),
    )

    private val classes = ProjectClasses(listOf(javaClassesDir), classpath = emptyList())

    private fun annotation(kit: String, method: String, type: String): AnnotationInfo =
        classes.find(kit)!!.methods.single { it.name == method }.annotation(type)!!

    @Test
    fun `adds the defaults of the members an annotation doesn't set`() {
        val declared = annotation(ACTIONS_GROUPS, "viewActions", "$META.StudioActionsGroup")
        assertNull(declared.string("xmlElement"))

        val group = classes.withDefaults(declared)

        assertEquals("actions", group.string("xmlElement"))
        assertEquals("io.jmix.flowui.action.view.ViewAction", group.string("actionClassFqn"))
        assertEquals(emptyList<String>(), group.strings("unsupportedTarget"))
        // A nested annotation's default, with its own defaults
        assertEquals(emptyList<String>(), group.annotations("excludedElementsInfo").single().strings("excludedTags"))
    }

    @Test
    fun `keeps the values an annotation sets, in nested annotations too`() {
        val element = classes.withDefaults(annotation(ELEMENTS, "sectionTooltip", "$META.StudioElement"))
        assertFalse(element.boolean("unlimitedCount")!!)
        assertTrue(classes.withDefaults(annotation(ELEMENTS, "sectionIcon", "$META.StudioElement")).boolean("unlimitedCount")!!)

        val children = classes.withDefaults(annotation(COMPONENTS, "h1", "$META.StudioComponent"))
            .annotations("availableChildren").single()
        assertEquals(Int.MAX_VALUE.toLong(), children.long("totalChildrenCount"))
        val tag = children.annotations("availableTags").single()
        assertEquals(0L, tag.long("maxCount"))
        assertFalse(tag.boolean("enableInspection")!!)
        val otherTag = classes.withDefaults(annotation(COMPONENTS, "html", "$META.StudioComponent"))
            .annotations("availableChildren").single().annotations("availableTags").first()
        assertTrue(otherTag.boolean("enableInspection")!!)
    }

    @Test
    fun `leaves an annotation whose class isn't found as it is`() {
        val unknown = AnnotationInfo("com.example.Missing", mapOf("value" to "x"))
        assertEquals(mapOf("value" to "x"), classes.withDefaults(unknown).values)
    }

    private companion object {
        const val META = "io.jmix.flowui.kit.meta"
        const val ACTIONS_GROUPS = "$META.actionsgroup.StudioActionsGroups"
        const val ELEMENTS = "$META.element.StudioElements"
        const val COMPONENTS = "$META.component.StudioComponents"
    }
}
