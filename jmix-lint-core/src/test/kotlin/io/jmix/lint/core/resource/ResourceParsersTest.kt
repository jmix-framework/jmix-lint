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
    }

    private fun write(path: String, text: String): ResourceFile {
        val file = dir.resolve(path)
        Files.createDirectories(file.parent)
        Files.writeString(file, text)
        return ResourceFile(dir, file)
    }
}
