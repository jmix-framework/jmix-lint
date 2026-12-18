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

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.Locator
import org.xml.sax.SAXParseException
import org.xml.sax.ext.DefaultHandler2
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants

class XmlDocument(val file: ResourceFile, val root: XmlElement) {

    /** Comments before the root element. */
    val prologComments: List<String>
        get() = root.precedingComments

    /**
     * The innermost element whose start tag, content or end tag contains the position. Without a column,
     * the first element that starts on the line, or the innermost element around the line.
     */
    fun elementAt(line: Int, column: Int?): XmlElement? {
        val elements = sequenceOf(root) + root.descendants()
        if (column == null) {
            elements.firstOrNull { it.line == line }?.let { return it }
        }
        val position = line to (column ?: 1)
        return elements.filter { comparePositions(it.line to it.column, position) <= 0 && comparePositions(position, it.endLine to it.endColumn) <= 0 }
            .lastOrNull()
    }

    private fun comparePositions(a: Pair<Int, Int>, b: Pair<Int, Int>): Int =
        compareValuesBy(a, b, { it.first }, { it.second })
}

/**
 * Why an XML file can't be parsed.
 *
 * @property message the parser's message
 * @property line line of the error, if the parser reports one
 */
class XmlError(val file: ResourceFile, val message: String, val line: Int?, val column: Int? = null)

/** A parsed XML file: either [document] or [error] is set. */
internal class ParsedXml(val document: XmlDocument?, val error: XmlError?)

/**
 * An XML element with the positions where it and its attributes start.
 *
 * @property name local name, e.g. `item` for `<item>` and `<m:item>`
 * @property line line of the `<` of the element's start tag
 * @property column column of the `<` of the element's start tag
 * @property precedingComments text of the comments between the previous sibling element (or the parent's
 * start tag) and this element, without `<!--` and `-->`
 */
class XmlElement internal constructor(
    val name: String,
    val namespace: String,
    val line: Int,
    val column: Int,
    val parent: XmlElement?,
    private val attributes: Map<String, String>,
    private val attributePositions: Map<String, Pair<Int, Int>>,
    val precedingComments: List<String>,
) {
    private val mutableChildren = mutableListOf<XmlElement>()
    private val textBuilder = StringBuilder()

    /** Line where the element ends: of its end tag, or of its start tag if it is empty. */
    var endLine: Int = line
        internal set

    /** Column right after the element's last character. */
    var endColumn: Int = column
        internal set

    val children: List<XmlElement>
        get() = mutableChildren

    /** The character data directly inside the element, CDATA sections included, as written. */
    val text: String
        get() = textBuilder.toString()

    /** Value of the attribute with this qualified name, e.g. `view` or `ext:index`. */
    fun attribute(name: String): String? = attributes[name]

    fun hasAttribute(name: String): Boolean = name in attributes

    /** Qualified names of the element's attributes, in document order. */
    internal val attributeNames: Set<String>
        get() = attributes.keys

    /** Line of the attribute; the element's line if the attribute isn't there. */
    fun attributeLine(name: String): Int = attributePositions[name]?.first ?: line

    /** Column of the attribute; the element's column if the attribute isn't there. */
    fun attributeColumn(name: String): Int = attributePositions[name]?.second ?: column

    /** Child and deeper elements, in document order. */
    fun descendants(): Sequence<XmlElement> = children.asSequence().flatMap { sequenceOf(it) + it.descendants() }

    internal fun add(child: XmlElement) {
        mutableChildren += child
    }

    internal fun appendText(ch: CharArray, start: Int, length: Int) {
        textBuilder.append(ch, start, length)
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
        val root = parseText(String(Files.readAllBytes(file.path), StandardCharsets.UTF_8))
        ParsedXml(root?.let { XmlDocument(file, it) }, null)
    } catch (e: SAXParseException) {
        ParsedXml(null, XmlError(file, e.message ?: e.toString(), e.lineNumber.takeIf { it > 0 }, e.columnNumber.takeIf { it > 0 }))
    } catch (e: Exception) {
        ParsedXml(null, XmlError(file, e.message ?: e.toString(), null))
    }

    /** The root element of XML that isn't a file of the project, e.g. a jar entry; null if it isn't well-formed. */
    fun parseRoot(content: String): XmlElement? = try {
        parseText(content)
    } catch (e: Exception) {
        null
    }

    private fun parseText(content: String): XmlElement? {
        // A byte order mark is legal in a file but not in the text handed to the parser.
        val text = content.removePrefix(BYTE_ORDER_MARK)
        val handler = Handler(text)
        val parser = parserFactory().newSAXParser()
        trySet { parser.setProperty("http://xml.org/sax/properties/lexical-handler", handler) }
        parser.parse(InputSource(StringReader(text)), handler)
        return handler.root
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
    private class Handler(private val text: String) : DefaultHandler2() {
        private var locator: Locator? = null
        private val lineStarts: IntArray = buildList {
            add(0)
            text.forEachIndexed { index, char -> if (char == '\n') add(index + 1) }
        }.toIntArray()
        private val stack = ArrayDeque<XmlElement>()
        private var comments = mutableListOf<String>()
        var root: XmlElement? = null

        override fun setDocumentLocator(locator: Locator) {
            this.locator = locator
        }

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            val tagStart = endOffset()?.let { tagEnd -> findTagStart(qName, tagEnd)?.let { it to tagEnd } }
            val values = LinkedHashMap<String, String>()
            val positions = HashMap<String, Pair<Int, Int>>()
            for (index in 0 until attributes.length) {
                val name = attributes.getQName(index)
                values[name] = attributes.getValue(index)
                if (tagStart != null) {
                    val (start, end) = tagStart
                    Regex("""\s${Regex.escape(name)}\s*=""").find(text.substring(start, end))
                        ?.let { positions[name] = positionOf(start + it.range.first + 1) }
                }
            }
            val (line, column) = tagStart?.let { positionOf(it.first) } ?: ((locator?.lineNumber ?: 1) to 1)
            val element = XmlElement(localName.ifEmpty { qName }, uri, line, column, stack.lastOrNull(), values, positions, comments)
            comments = mutableListOf()
            stack.lastOrNull()?.add(element) ?: run { root = element }
            stack.addLast(element)
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            val element = stack.removeLastOrNull() ?: return
            endOffset()?.let(::positionOf)?.let { (line, column) ->
                element.endLine = line
                element.endColumn = column
            }
            // Comments at the end of an element precede no sibling
            comments = mutableListOf()
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            stack.lastOrNull()?.appendText(ch, start, length)
        }

        override fun comment(ch: CharArray, start: Int, length: Int) {
            comments += String(ch, start, length)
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

        private fun positionOf(offset: Int): Pair<Int, Int> {
            val line = lineOf(offset)
            return line to offset - lineStarts[line - 1] + 1
        }
    }
}
