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

package io.jmix.lint.core.jmix

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.resource.ResourceFile

/**
 * A message bundle: `messages.properties` and its localized variants, such as `messages_ru.properties`.
 *
 * @property basename resource path without locale and extension, e.g. `com/company/app/messages`
 * @property files files by locale code; [DEFAULT_LOCALE] for the file without a locale
 */
class MessageBundle(val basename: String, val files: Map<String, ResourceFile>) {

    /** File name without directories, e.g. `messages`. */
    val name: String
        get() = basename.substringAfterLast('/')

    /** Locale codes, counting the file without a locale as English, as Studio does. */
    val locales: Set<String>
        get() = files.keys.map { if (it == DEFAULT_LOCALE) "en" else it }.toSet()

    override fun toString(): String = basename

    companion object {
        const val DEFAULT_LOCALE = ""
    }
}

/**
 * A message pack listed in `@MessageSourceBasenames` of an application or Jmix module class.
 *
 * @property bundle the pack's files in this module; null if there are none
 */
class MessagePack(val declaringClass: ClassInfo, val basename: String, val bundle: MessageBundle?)

/**
 * The module's message bundles, found the way Studio finds them: the main bundle `messages` in the base
 * package of the application class (`@SpringBootApplication`) or Jmix module class (`@JmixModule`), plus
 * the packs listed in `@MessageSourceBasenames` of those classes.
 */
class ModuleMessages(val bundles: List<MessageBundle>, val packs: List<MessagePack>)

fun LintContext.moduleMessages(): ModuleMessages {
    val configurationClasses = classes.projectClasses
        .filter { it.hasAnnotation(Spring.SPRING_BOOT_APPLICATION, Jmix.JMIX_MODULE) }
    val mainBundles = configurationClasses.mapNotNull { messageBundle("${it.packageName.replace('.', '/')}/messages") }
    val packs = configurationClasses.flatMap { configurationClass ->
        val basePackage = configurationClass.packageName.replace('.', '/')
        configurationClass.annotation(Jmix.MESSAGE_SOURCE_BASENAMES)?.strings("value").orEmpty().map { basename ->
            val bundle = messageBundle(basename.trim('/')) ?: messageBundle("$basePackage/${basename.trim('/')}")
            MessagePack(configurationClass, basename, bundle)
        }
    }
    val bundles = (mainBundles + packs.mapNotNull { it.bundle }).distinctBy { it.basename }
    return ModuleMessages(bundles, packs)
}

/** The bundle with this basename in the module's resources; null if it has no files. */
fun LintContext.messageBundle(basename: String): MessageBundle? {
    val directory = basename.substringBeforeLast('/', "")
    val name = basename.substringAfterLast('/')
    val localeSuffix = Regex("""${Regex.escape(name)}(?:_([A-Za-z]{2,3}(?:_[A-Za-z0-9]+)*))?\.properties""")
    val files = resources.filesIn(directory)
        .mapNotNull { file -> localeSuffix.matchEntire(file.fileName)?.let { (it.groupValues[1]) to file } }
        .distinctBy { it.first }
        .toMap()
    return if (files.isEmpty()) null else MessageBundle(basename, files)
}
