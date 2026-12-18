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

package io.jmix.lint.core.rules.view

import io.jmix.lint.core.resource.XmlElement
import java.util.IdentityHashMap

/**
 * Merges a view descriptor into the descriptors it extends as Jmix does (`XmlInheritanceProcessor.process` of
 * `jmix-flowui` 3.0.3). Starting from the root elements, an element of the extending descriptor is merged into a
 * child of the element its parent was merged into: a fetch plan property with the same `name`; a fetch plan with
 * the same `name` and `entity` or `class`, else the first fetch plan if the containers around both have the same
 * id; a button without an id with the same `action`; a column without an id with the same `property`, else `key`;
 * an element with the same `id`; and an element of another kind the single child with its name that wasn't just
 * added. Merging adds the extending element's attributes, replaces the text if the extending element has any, and
 * merges its children in turn; an element that isn't matched is added with its children, at `ext:index` if it has
 * one. An element that is matched also moves to its `ext:index`.
 *
 * Jmix throws for an `ext:index` out of range and for a fetch plan property without a name; here the element is
 * left where it is, or added.
 */
internal object DescriptorMerge {

    /**
     * The elements of the descriptors that were merged into an element ([sources], those of the base descriptor
     * first) and the element that gave each attribute its value, the last that had it.
     */
    class Origin(val sources: List<XmlElement>, val attributes: Map<String, XmlElement>)

    class Result(val root: XmlElement, val origins: Map<XmlElement, Origin>)

    /** Merges the root elements of [chain], the base descriptor's first and the extending descriptor's last. */
    fun merge(chain: List<XmlElement>): Result {
        require(chain.isNotEmpty())
        val root = copyOf(chain.first(), null)
        chain.drop(1).forEach { process(root, it, isRoot = true) }
        val origins = IdentityHashMap<XmlElement, Origin>()
        return Result(root.build(null, origins), origins)
    }

    private class Node(val name: String, val namespace: String, var parent: Node?) {
        val attributes = LinkedHashMap<String, Pair<String, XmlElement>>()
        val children = mutableListOf<Node>()
        val sources = mutableListOf<XmlElement>()
        var text = ""

        fun attribute(name: String): String? = attributes[name]?.first

        fun build(parent: XmlElement?, origins: MutableMap<XmlElement, Origin>): XmlElement {
            val last = sources.last()
            val element = XmlElement(
                name,
                namespace,
                last.line,
                last.column,
                parent,
                attributes.mapValues { it.value.first },
                attributes.mapValues { (name, value) -> value.second.attributeLine(name) to value.second.attributeColumn(name) },
                last.precedingComments,
            )
            element.endLine = last.endLine
            element.endColumn = last.endColumn
            if (text.isNotEmpty()) element.appendText(text.toCharArray(), 0, text.length)
            origins[element] = Origin(sources.toList(), attributes.mapValues { it.value.second })
            children.forEach { element.add(it.build(element, origins)) }
            return element
        }
    }

    private fun copyOf(element: XmlElement, parent: Node?): Node {
        val node = Node(element.name, element.namespace, parent)
        node.sources += element
        element.attributeNames.forEach { node.attributes[it] = element.attribute(it)!! to element }
        node.text = element.text
        element.children.forEach { node.children += copyOf(it, node) }
        return node
    }

    private fun process(result: Node, ext: XmlElement, isRoot: Boolean) {
        if (ext.text.isNotBlank()) result.text = ext.text
        result.sources += ext
        for (name in ext.attributeNames) {
            if (isRoot && name == EXTENDS || name == EXT_INDEX || name == XMLNS || name.startsWith("$XMLNS:")) continue
            result.attributes[name] = ext.attribute(name)!! to ext
        }
        val parent = result.parent
        val index = ext.attribute(EXT_INDEX)?.trim()?.toIntOrNull()
        if (!isRoot && parent != null && index != null && index in 0..parent.children.size) {
            parent.children.remove(result)
            parent.children.add(minOf(index, parent.children.size), result)
        }
        val justAdded = mutableListOf<Node>()
        for (child in ext.children) {
            val target = if (hasLocator(child)) {
                locate(result, child, ext)
            } else {
                result.children.singleOrNull { it.name == child.name }?.takeIf { node -> justAdded.none { it === node } }
            }
            if (target != null) process(target, child, isRoot = false) else addNew(result, child, justAdded)
        }
    }

    private fun addNew(result: Node, ext: XmlElement, justAdded: MutableList<Node>) {
        val node = Node(ext.name, ext.namespace, result)
        val index = ext.attribute(EXT_INDEX)?.trim()?.toIntOrNull()
        if (index != null && index in 0..result.children.size) result.children.add(index, node) else result.children += node
        justAdded += node
        process(node, ext, isRoot = false)
    }

    /** Whether Jmix has a target locator for the element, which then is added unless the locator finds a match. */
    private fun hasLocator(ext: XmlElement): Boolean =
        ext.name == PROPERTY ||
            ext.name == FETCH_PLAN ||
            ext.name == BUTTON && ext.attribute(ID) == null && ext.attribute(ACTION) != null ||
            ext.name == COLUMN && ext.attribute(ID) == null && (ext.attribute(PROPERTY) != null || ext.attribute(KEY) != null) ||
            !ext.attribute(ID).isNullOrBlank()

    private fun locate(result: Node, ext: XmlElement, extParent: XmlElement): Node? = when {
        ext.name == PROPERTY -> ext.attribute(NAME)?.let { name -> result.children.firstOrNull { it.attribute(NAME) == name } }
        ext.name == FETCH_PLAN -> locateFetchPlan(result, ext, extParent)
        ext.name == BUTTON && ext.attribute(ID) == null && ext.attribute(ACTION) != null ->
            result.children.firstOrNull { it.attribute(ACTION) == ext.attribute(ACTION) }
        ext.name == COLUMN && ext.attribute(ID) == null && (ext.attribute(PROPERTY) != null || ext.attribute(KEY) != null) -> {
            val key = if (ext.attribute(PROPERTY) != null) PROPERTY else KEY
            result.children.firstOrNull { it.attribute(key) == ext.attribute(key) }
        }
        else -> result.children.firstOrNull { it.attribute(ID) == ext.attribute(ID) }
    }

    private fun locateFetchPlan(result: Node, ext: XmlElement, extParent: XmlElement): Node? {
        val name = ext.attribute(NAME)
        val entity = ext.attribute(ENTITY)
        val className = ext.attribute(CLASS)
        if (name != null) {
            result.children.firstOrNull {
                it.attribute(NAME) == name &&
                    (entity != null && entity == it.attribute(ENTITY) || className != null && className == it.attribute(CLASS))
            }?.let { return it }
        }
        if (result.attribute(ID) == extParent.attribute(ID)) return result.children.firstOrNull { it.name == FETCH_PLAN }
        return null
    }

    private const val EXTENDS = "extends"
    private const val EXT_INDEX = "ext:index"
    private const val XMLNS = "xmlns"
    private const val ID = "id"
    private const val NAME = "name"
    private const val ENTITY = "entity"
    private const val CLASS = "class"
    private const val ACTION = "action"
    private const val KEY = "key"
    private const val PROPERTY = "property"
    private const val FETCH_PLAN = "fetchPlan"
    private const val BUTTON = "button"
    private const val COLUMN = "column"
}
