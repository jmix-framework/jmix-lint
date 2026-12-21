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

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors

/**
 * A file in one of the module's resource directories.
 *
 * @property root the resource directory
 */
class ResourceFile(val root: Path, val path: Path) {

    /** Path relative to the resource directory with `/` separators, as on the classpath, e.g. `com/company/app/menu.xml`. */
    val resourcePath: String = root.relativize(path).toString().replace(File.separatorChar, '/')

    val fileName: String
        get() = path.fileName.toString()

    override fun toString(): String = resourcePath
}

/**
 * The module's resource files. Like [io.jmix.lint.core.bytecode.ProjectClasses], create one instance per
 * lint run: parsed files are cached.
 */
class ProjectResources(private val resourceDirs: List<Path>) {

    /** All files, sorted by resource path; a path in an earlier resource dir comes first. */
    val files: List<ResourceFile> by lazy {
        resourceDirs.filter { Files.isDirectory(it) }
            .flatMap { dir ->
                Files.walk(dir).use { paths ->
                    paths.filter { Files.isRegularFile(it) }.map { ResourceFile(dir, it) }.collect(Collectors.toList())
                }
            }
            .sortedBy { it.resourcePath }
    }

    private val rootElements = HashMap<Path, String?>()
    private val xmlCache = HashMap<Path, ParsedXml>()
    private val propertiesCache = HashMap<Path, PropertiesDocument>()

    /** Files in the directory [resourceDir] (a resource path such as `com/company/app`), not recursive. */
    fun filesIn(resourceDir: String): List<ResourceFile> {
        val prefix = resourceDir.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        return files.filter { it.resourcePath.startsWith(prefix) && '/' !in it.resourcePath.substring(prefix.length) }
    }

    /**
     * Parsed XML files whose root element has the local name [rootElement], e.g. `menu-config`. Files
     * that aren't well-formed are left out; [xmlErrors] lists them.
     */
    fun xmlDocuments(rootElement: String): List<XmlDocument> = xmlFiles(rootElement).mapNotNull { xml(it) }

    /** Why XML files with the root element [rootElement] can't be parsed, e.g. a tag that isn't closed. */
    fun xmlErrors(rootElement: String): List<XmlError> = xmlFiles(rootElement).mapNotNull { parsed(it).error }

    /** The parsed XML file; null if it isn't well-formed. */
    fun xml(file: ResourceFile): XmlDocument? = parsed(file).document

    private fun parsed(file: ResourceFile): ParsedXml = xmlCache.getOrPut(file.path) { XmlParser.read(file) }

    private fun xmlFiles(rootElement: String): List<ResourceFile> =
        files.filter { it.fileName.endsWith(".xml") }
            .filter { file -> rootElement(file.path) == rootElement }

    // Not getOrPut, which takes a stored null for a missing value: a file without a root element is read once too
    private fun rootElement(path: Path): String? =
        if (path in rootElements) rootElements[path] else XmlParser.rootElementName(path).also { rootElements[path] = it }

    fun properties(file: ResourceFile): PropertiesDocument =
        propertiesCache.getOrPut(file.path) { PropertiesParser.parse(file) }
}
