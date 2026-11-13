package io.jmix.lint.core.resource

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.Locator
import org.xml.sax.SAXParseException
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants

class XmlDocument(val file: ResourceFile, val root: XmlElement)

/**
 * Why an XML file can't be parsed.
 *
 * @property message the parser's message
 * @property line line of the error, if the parser reports one
 */
class XmlError(val file: ResourceFile, val message: String, val line: Int?)

/** A parsed XML file: either [document] or [error] is set. */
internal class ParsedXml(val document: XmlDocument?, val error: XmlError?)

/**
 * An XML element with the lines where it and its attributes start.
 *
 * @property name local name, e.g. `item` for `<item>` and `<m:item>`
 * @property line line of the element's start tag
 */
class XmlElement internal constructor(
    val name: String,
    val namespace: String,
    val line: Int,
    val parent: XmlElement?,
    private val attributes: Map<String, String>,
    private val attributeLines: Map<String, Int>,
) {
    private val mutableChildren = mutableListOf<XmlElement>()

    val children: List<XmlElement>
        get() = mutableChildren

    /** Value of the attribute with this qualified name, e.g. `view` or `ext:index`. */
    fun attribute(name: String): String? = attributes[name]

    fun hasAttribute(name: String): Boolean = name in attributes

    /** Line of the attribute; the element's line if the attribute isn't there. */
    fun attributeLine(name: String): Int = attributeLines[name] ?: line

    /** Child and deeper elements, in document order. */
    fun descendants(): Sequence<XmlElement> = children.asSequence().flatMap { sequenceOf(it) + it.descendants() }

    internal fun add(child: XmlElement) {
        mutableChildren += child
    }

    override fun toString(): String = "<$name> at line $line"
}

internal object XmlParser {

    /** Local name of the root element, read without parsing the whole file; null if unreadable. */
    fun rootElementName(path: Path): String? = try {
        Files.newInputStream(path).use { input ->
            val reader = inputFactory().createXMLStreamReader(input)
            try {
                while (reader.hasNext()) {
                    if (reader.next() == XMLStreamConstants.START_ELEMENT) return reader.localName
                }
                null
            } finally {
                reader.close()
            }
        }
    } catch (e: Exception) {
        null
    }

    /** The parsed file; null if it isn't well-formed. */
    fun parse(file: ResourceFile): XmlDocument? = read(file).document

    fun read(file: ResourceFile): ParsedXml = try {
        // A byte order mark is legal in a file but not in the text handed to the parser.
        val text = String(Files.readAllBytes(file.path), StandardCharsets.UTF_8).removePrefix(BYTE_ORDER_MARK)
        val handler = Handler(text)
        parserFactory().newSAXParser().parse(InputSource(StringReader(text)), handler)
        ParsedXml(handler.root?.let { XmlDocument(file, it) }, null)
    } catch (e: SAXParseException) {
        ParsedXml(null, XmlError(file, e.message ?: e.toString(), e.lineNumber.takeIf { it > 0 }))
    } catch (e: Exception) {
        ParsedXml(null, XmlError(file, e.message ?: e.toString(), null))
    }

    private const val BYTE_ORDER_MARK = "\uFEFF"

    private fun inputFactory(): XMLInputFactory = XMLInputFactory.newFactory().apply {
        trySet { setProperty(XMLInputFactory.SUPPORT_DTD, false) }
        trySet { setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false) }
    }

    private fun parserFactory(): SAXParserFactory = SAXParserFactory.newInstance().apply {
        isNamespaceAware = true
        trySet { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        trySet { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        trySet { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        trySet { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    }

    /** XML parsers on the build classpath may not support every setting. */
    private inline fun trySet(action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            // Keep the parser's default.
        }
    }

    /**
     * SAX reports the position where a start tag ends. The start of the tag, and of each attribute, is
     * found by searching the text backwards from there.
     */
    private class Handler(private val text: String) : DefaultHandler() {
        private var locator: Locator? = null
        private val lineStarts: IntArray = buildList {
            add(0)
            text.forEachIndexed { index, char -> if (char == '\n') add(index + 1) }
        }.toIntArray()
        private val stack = ArrayDeque<XmlElement>()
        var root: XmlElement? = null

        override fun setDocumentLocator(locator: Locator) {
            this.locator = locator
        }

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            val tagStart = endOffset()?.let { tagEnd -> findTagStart(qName, tagEnd)?.let { it to tagEnd } }
            val values = LinkedHashMap<String, String>()
            val lines = HashMap<String, Int>()
            for (index in 0 until attributes.length) {
                val name = attributes.getQName(index)
                values[name] = attributes.getValue(index)
                if (tagStart != null) {
                    val (start, end) = tagStart
                    Regex("""\s${Regex.escape(name)}\s*=""").find(text.substring(start, end))
                        ?.let { lines[name] = lineOf(start + it.range.first + 1) }
                }
            }
            val line = tagStart?.let { lineOf(it.first) } ?: locator?.lineNumber ?: 1
            val element = XmlElement(localName.ifEmpty { qName }, uri, line, stack.lastOrNull(), values, lines)
            stack.lastOrNull()?.add(element) ?: run { root = element }
            stack.addLast(element)
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            stack.removeLastOrNull()
        }

        private fun endOffset(): Int? {
            val locator = locator ?: return null
            val line = locator.lineNumber
            if (line < 1 || line > lineStarts.size) return null
            return (lineStarts[line - 1] + locator.columnNumber - 1).coerceIn(0, text.length)
        }

        private fun findTagStart(qName: String, tagEnd: Int): Int? {
            var from = tagEnd - 1
            while (from >= 0) {
                val start = text.lastIndexOf("<$qName", from)
                if (start < 0) return null
                val after = text.getOrNull(start + qName.length + 1)
                if (after == null || after.isWhitespace() || after == '/' || after == '>') return start
                from = start - 1
            }
            return null
        }

        private fun lineOf(offset: Int): Int {
            val index = lineStarts.binarySearch(offset)
            return if (index >= 0) index + 1 else -index - 1
        }
    }
}
