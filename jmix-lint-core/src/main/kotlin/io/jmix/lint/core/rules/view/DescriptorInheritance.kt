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

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.resource.XmlParser
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.IdentityHashMap
import java.util.zip.ZipFile
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * A view descriptor merged into the descriptors it extends, as Jmix merges them ([DescriptorMerge]); the descriptor
 * itself if it extends none. [complete] is false if one of them isn't found or the chain loops: those found are
 * merged, and an id that isn't found then isn't known to be missing.
 */
internal class DescriptorScope private constructor(
    /** The root element of the merged descriptor. */
    val root: XmlElement,
    val complete: Boolean,
    private val ownRoot: XmlElement,
    private val origins: Map<XmlElement, DescriptorMerge.Origin>?,
) {

    /** The elements of the merged descriptor, in document order. */
    fun all(): Sequence<XmlElement> = sequenceOf(root) + root.descendants()

    /** The first element whose `id` is [id]. */
    fun byId(id: String): XmlElement? = all().firstOrNull { it.attribute(DescriptorElements.ID) == id }

    /**
     * The element a `@Subscribe` or `@Install` targets by its id; for a component path such as `dataGrid.create`, an
     * action or another part of a component, the component, whose parts aren't looked up.
     */
    fun findTarget(id: String, target: String): XmlElement? =
        byId(if (target == Subscription.COMPONENT) id.substringBefore('.') else id)

    /** The `data` elements of the merged descriptor. */
    fun dataElements(): List<XmlElement> = root.children.filter { it.name == DATA }

    /**
     * The element of the descriptor itself, not of one it extends, that gives the merged [element] its [attribute],
     * or that was merged into it if [attribute] is null or the element doesn't have it; null if only the
     * descriptors it extends do. Findings about a merged element are reported there, so that a descriptor isn't
     * reported for what it inherits and the parent isn't reported twice.
     */
    fun own(element: XmlElement, attribute: String? = null): XmlElement? {
        if (origins == null) return element
        val origin = origins[element] ?: return null
        if (attribute != null) origin.attributes[attribute]?.let { return it.takeIf(::isOwn) }
        return origin.sources.lastOrNull(::isOwn)
    }

    private fun isOwn(source: XmlElement): Boolean = generateSequence(source) { it.parent }.last() === ownRoot

    companion object {
        private const val DATA = "data"

        /** [chain]: the descriptor's root element, then those of the descriptors it extends, as far as found. */
        fun of(chain: List<XmlElement>, complete: Boolean): DescriptorScope {
            val own = chain.first()
            if (chain.size == 1) return DescriptorScope(own, complete, own, null)
            val merged = DescriptorMerge.merge(chain.reversed())
            return DescriptorScope(merged.root, complete, own, merged.origins)
        }
    }
}

/**
 * Follows the `extends` attribute of view descriptors. Jmix reads the descriptor it names as a resource of the
 * classpath (`Resources.getResourceAsStream`), so it is looked up among the module's resources, the resources of
 * the modules of the build it depends on and the class directories and jars of its compile classpath, by its path
 * without a leading `/` or `classpath:`.
 */
internal class DescriptorInheritance(private val context: LintContext) {

    private val moduleFiles by lazy { context.resources.files.associateBy { it.resourcePath } }

    private val found = HashMap<String, XmlElement?>()

    private val scopes = IdentityHashMap<XmlElement, DescriptorScope>()

    fun scope(document: XmlDocument): DescriptorScope = scope(document.root)

    fun scope(root: XmlElement): DescriptorScope = scopes.getOrPut(root) { follow(root) }

    private fun follow(root: XmlElement): DescriptorScope {
        val roots = mutableListOf(root)
        val seen = hashSetOf<String>()
        while (true) {
            val path = roots.last().attribute(EXTENDS)?.let(::resourcePath)?.takeIf { it.isNotEmpty() }
                ?: return DescriptorScope.of(roots, complete = true)
            if (!seen.add(path) || roots.size > MAX_DEPTH) return DescriptorScope.of(roots, complete = false)
            roots += find(path) ?: return DescriptorScope.of(roots, complete = false)
        }
    }

    private fun find(path: String): XmlElement? {
        if (path in found) return found[path]
        val root = moduleFiles[path]?.let { context.resources.xml(it)?.root }
            ?: (context.projectResources + context.classpath).firstNotNullOfOrNull { entry -> read(entry, path) }
        found[path] = root
        return root
    }

    private fun read(entry: Path, path: String): XmlElement? = try {
        when {
            entry.isDirectory() -> entry.resolve(path).takeIf { it.isRegularFile() }?.let { parse(Files.readAllBytes(it)) }
            entry.isRegularFile() && entry.name.endsWith(".jar") -> ZipFile(entry.toFile()).use { zip ->
                zip.getEntry(path)?.let { zip.getInputStream(it).use { input -> parse(input.readBytes()) } }
            }
            else -> null
        }
    } catch (e: Exception) {
        null
    }

    private fun parse(bytes: ByteArray): XmlElement? = XmlParser.parseRoot(String(bytes, StandardCharsets.UTF_8))

    private companion object {
        const val EXTENDS = "extends"
        const val CLASSPATH_PREFIX = "classpath:"

        /** Chains of descriptors are followed this deep at most. */
        const val MAX_DEPTH = 32

        fun resourcePath(value: String): String = value.trim().removePrefix(CLASSPATH_PREFIX).trimStart('/')
    }
}
