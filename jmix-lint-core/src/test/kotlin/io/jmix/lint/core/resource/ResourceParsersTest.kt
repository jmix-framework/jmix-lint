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

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ResourceParsersTest {

    @TempDir
    lateinit var dir: Path

    @Test
    fun `XML elements and attributes keep the lines where they start`() {
        val file = write(
            "views/view.xml",
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <view xmlns="http://jmix.io/schema/flowui/view"
                  title="Title">
                <!-- <layout> in a comment -->
                <layout>
                    <button id="ok"
                            text="OK"
                            enabled="false"/>
                </layout>
            </view>
            """.trimIndent(),
        )

        val root = XmlParser.parse(file)!!.root
        val layout = root.children.single()
        val button = layout.children.single()

        assertEquals("view", root.name)
        assertEquals("http://jmix.io/schema/flowui/view", root.namespace)
        assertEquals(2, root.line)
        assertEquals(3, root.attributeLine("title"))
        assertEquals(5, layout.line)
        assertEquals(6, button.line)
        assertEquals(7, button.attributeLine("text"))
        assertEquals(8, button.attributeLine("enabled"))
        assertEquals(6, button.attributeLine("missing"))
        assertEquals("false", button.attribute("enabled"))
        assertEquals(listOf("layout", "button"), root.descendants().map { it.name }.toList())
        assertEquals(listOf(1, 5, 9), listOf(root.column, layout.column, button.column))
        assertEquals(7, root.attributeColumn("title"))
        assertEquals(17, button.attributeColumn("enabled"))
        assertEquals(10 to 8, root.endLine to root.endColumn)
        assertEquals(8 to 34, button.endLine to button.endColumn)
    }

    @Test
    fun `XML comments are kept with the element that follows them, and elements are found by position`() {
        val document = XmlParser.parse(
            write(
                "menu.xml",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!--suppress JmixA -->
                <menu-config>
                    <!--suppress JmixB -->
                    <menu id="first">
                        <!-- inside first -->
                    </menu>
                    text
                    <!--suppress JmixC-->
                    <item id="second"
                          view="Second"/>
                </menu-config>
                """.trimIndent(),
            ),
        )!!
        val (first, second) = document.root.children

        assertEquals(listOf("suppress JmixA "), document.prologComments)
        assertEquals(listOf("suppress JmixB "), first.precedingComments)
        assertEquals(listOf("suppress JmixC"), second.precedingComments)
        assertEquals(second, document.elementAt(11, second.attributeColumn("view")))
        assertEquals(second, document.elementAt(10, null))
        assertEquals(first, document.elementAt(6, 9))
        assertEquals(document.root, document.elementAt(8, 5))
    }

    @Test
    fun `root element is read without parsing the file, and broken XML is listed with its error`() {
        val good = write("good.xml", "<?xml version=\"1.0\"?>\n<!-- comment -->\n<fetchPlans><fetchPlan/></fetchPlans>")
        val broken = write("broken.xml", "<menu-config>\n<item>\n</menu-config>")
        val resources = ProjectResources(listOf(dir))

        assertEquals("fetchPlans", XmlParser.rootElementName(good.path))
        assertNull(XmlParser.parse(broken))
        assertEquals(listOf("good.xml"), resources.xmlDocuments("fetchPlans").map { it.file.resourcePath })
        assertEquals(emptyList<XmlError>(), resources.xmlErrors("fetchPlans"))
        assertEquals(emptyList<XmlDocument>(), resources.xmlDocuments("menu-config"))
        val error = resources.xmlErrors("menu-config").single()
        assertEquals("broken.xml", error.file.resourcePath)
        assertEquals(3, error.line)
        assertTrue(error.message.isNotBlank())
    }

    @Test
    fun `the root element of each XML file is read once, also when it has none`() {
        val empty = write("menu.xml", "")
        val resources = ProjectResources(listOf(dir))

        assertEquals(emptyList<XmlDocument>(), resources.xmlDocuments("menu-config"))
        // Within a run files don't change: one written since is seen as it was
        Files.writeString(empty.path, "<menu-config/>")
        assertEquals(emptyList<XmlDocument>(), resources.xmlDocuments("menu-config"))
        assertEquals("menu-config", ProjectResources(listOf(dir)).xmlDocuments("menu-config").single().root.name)
    }

    @Test
    fun `XML that starts with a byte order mark is parsed`() {
        write("menu.xml", "\uFEFF<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<menu-config>\n    <item id=\"a\"/>\n</menu-config>")
        val resources = ProjectResources(listOf(dir))

        val item = resources.xmlDocuments("menu-config").single().root.children.single()

        assertEquals(3, item.line)
        assertEquals(emptyList<XmlError>(), resources.xmlErrors("menu-config"))
    }

    @Test
    fun `properties are read like java util Properties, with their first line`() {
        val entries = PropertiesParser.parse(
            """
            # comment
            ! another comment
            plain=value
              indented : colon separated
            spaced value
            multi=first \
                  second
            escaped\ key=café\tx
            empty=
            """.trimIndent()
        )

        assertEquals(
            listOf(
                Triple("plain", "value", 3),
                Triple("indented", "colon separated", 4),
                Triple("spaced", "value", 5),
                Triple("multi", "first second", 6),
                Triple("escaped key", "café\tx", 8),
                Triple("empty", "", 9),
            ),
            entries.map { Triple(it.key, it.value, it.line) },
        )
        assertEquals(listOf(1, 3, 1, 1, 1, 1), entries.map { it.column })
        assertEquals(7, entries.single { it.key == "multi" }.endLine)
    }

    @Test
    fun `properties keep the comments before them`() {
        val document = PropertiesParser.read(
            """
            # suppress inspection "JmixA" for whole file

            # header
            first=1
            # suppress inspection "JmixB"

            ! other
            second=2
            third=3
            """.trimIndent()
        )

        assertEquals(listOf("# suppress inspection \"JmixA\" for whole file", "# header"), document.leadingComments)
        assertEquals(document.leadingComments, document.entries[0].precedingComments)
        assertEquals(listOf("# suppress inspection \"JmixB\"", "! other"), document.entries[1].precedingComments)
        assertEquals(emptyList<String>(), document.entries[2].precedingComments)
    }

    private fun write(path: String, text: String): ResourceFile {
        val file = dir.resolve(path)
        Files.createDirectories(file.parent)
        Files.writeString(file, text)
        return ResourceFile(dir, file)
    }
}
