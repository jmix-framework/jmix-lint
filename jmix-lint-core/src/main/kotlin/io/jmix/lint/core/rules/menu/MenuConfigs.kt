package io.jmix.lint.core.rules.menu

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.resource.XmlParser
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties
import java.util.zip.ZipFile
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * Menu configuration files (`menu.xml`), recognized by their root element.
 * Each file is checked on its own; Studio also merges the files listed in `jmix.ui.menu-config`.
 */
internal object MenuConfigs {
    const val ROOT = "menu-config"

    private const val MODULE_PROPERTIES = "module.properties"
    private const val MENU_CONFIG_PROPERTY = "jmix.ui.menu-config"

    fun of(context: LintContext): List<XmlDocument> = context.resources.xmlDocuments(ROOT)

    /** Root elements of the module's menu configuration files and of those of the add-ons ([ofLibraries]). */
    fun withLibraries(context: LintContext): List<XmlElement> = of(context).map { it.root } + ofLibraries(context)

    /**
     * Root elements of the menu configuration files of the Jmix modules on the classpath (add-ons) and of the
     * modules of the build that the module depends on, which name them in `jmix.ui.menu-config` of their
     * `module.properties`, as Studio's `CommonMenuLoader` finds them. Not files of this module, so nothing is
     * reported in them. A module of the build is on the classpath as its class directories; its menu is in its
     * resources ([LintContext.projectResources]).
     */
    fun ofLibraries(context: LintContext): List<XmlElement> =
        (context.classpath + context.projectResources).flatMap { entry ->
            try {
                when {
                    entry.isDirectory() -> directoryMenus(entry)
                    entry.isRegularFile() && entry.name.endsWith(".jar") -> jarMenus(entry)
                    else -> emptyList()
                }
            } catch (e: Exception) {
                emptyList()
            }
        }.filter { it.name == ROOT }

    private fun jarMenus(jar: Path): List<XmlElement> = ZipFile(jar.toFile()).use { zip ->
        zip.entries().asSequence()
            .filter { it.name == MODULE_PROPERTIES || it.name.endsWith("/$MODULE_PROPERTIES") }
            .flatMap { properties -> menuPaths(zip.getInputStream(properties)) }
            .mapNotNull { path -> zip.getEntry(path)?.let { zip.getInputStream(it).use(::parse) } }
            .toList()
    }

    private fun directoryMenus(directory: Path): List<XmlElement> =
        Files.walk(directory).use { paths -> paths.filter { it.name == MODULE_PROPERTIES }.toList() }
            .flatMap { properties -> menuPaths(Files.newInputStream(properties)) }
            .mapNotNull { path -> directory.resolve(path).takeIf { it.isRegularFile() }?.let { Files.newInputStream(it).use(::parse) } }

    /** Classpath resources listed in `jmix.ui.menu-config`, e.g. `io/jmix/securityflowui/menu.xml`. */
    private fun menuPaths(input: InputStream): List<String> {
        val properties = input.use { Properties().apply { load(it) } }
        val value = properties.getProperty(MENU_CONFIG_PROPERTY) ?: return emptyList()
        return value.split(Regex("[\\s,]+")).map { it.removePrefix("+").trimStart('/') }.filter(String::isNotEmpty)
    }

    private fun parse(input: InputStream): XmlElement? = XmlParser.parseRoot(String(input.readBytes(), StandardCharsets.UTF_8))
}
