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

import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * The configuration files that the Jmix modules of [entries] name in their `module.properties`: add-ons on the
 * classpath, and the modules of the build that the module depends on, whose resources are directories. Jmix reads
 * them in this way for the whole application, such as the menus of `jmix.ui.menu-config` and the fetch plans of
 * `jmix.core.fetch-plans-config`. Read once per run; not files of this module, so nothing is reported in them.
 */
class ModuleConfigs(private val entries: List<Path>) {

    /** The `module.properties` of each entry, with a way to read the entry's files. */
    private val modules: List<Module> by lazy {
        entries.flatMap { entry ->
            try {
                when {
                    entry.isDirectory() -> directoryModules(entry)
                    entry.isRegularFile() && entry.name.endsWith(".jar") -> jarModules(entry)
                    else -> emptyList()
                }
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    private val files = ConcurrentHashMap<Pair<String, String>, List<XmlElement>>()

    /**
     * Root elements of the files that [property] lists, such as `io/jmix/securityflowui/menu.xml`, whose root is
     * [root]; in the order of the entries, as Jmix reads the modules it depends on first.
     */
    fun files(property: String, root: String): List<XmlElement> = files.getOrPut(property to root) {
        modules.flatMap { module ->
            val value = module.properties.getProperty(property) ?: return@flatMap emptyList()
            value.split(Regex("[\\s,]+")).map { it.removePrefix("+").trimStart('/') }.filter(String::isNotEmpty)
                .mapNotNull { path ->
                    try {
                        module.read(path)?.let { XmlParser.parseRoot(String(it, StandardCharsets.UTF_8)) }
                    } catch (e: Exception) {
                        null
                    }
                }
        }.filter { it.name == root }
    }

    private class Module(val properties: Properties, val read: (String) -> ByteArray?)

    private fun jarModules(jar: Path): List<Module> = ZipFile(jar.toFile()).use { zip ->
        zip.entries().asSequence()
            .filter { it.name == MODULE_PROPERTIES || it.name.endsWith("/$MODULE_PROPERTIES") }
            .map { entry -> load(zip.getInputStream(entry)) }
            .filter { !it.isEmpty }
            .toList()
    }.map { properties ->
        Module(properties) { path -> ZipFile(jar.toFile()).use { zip -> zip.getEntry(path)?.let { zip.getInputStream(it).readBytes() } } }
    }

    private fun directoryModules(directory: Path): List<Module> =
        Files.walk(directory).use { paths -> paths.filter { it.name == MODULE_PROPERTIES }.toList() }
            .map { load(Files.newInputStream(it)) }
            .filter { !it.isEmpty }
            .map { properties -> Module(properties) { path -> directory.resolve(path).takeIf { it.isRegularFile() }?.let(Files::readAllBytes) } }

    private fun load(input: InputStream): Properties = input.use { Properties().apply { load(it) } }

    private companion object {
        const val MODULE_PROPERTIES = "module.properties"
    }
}
