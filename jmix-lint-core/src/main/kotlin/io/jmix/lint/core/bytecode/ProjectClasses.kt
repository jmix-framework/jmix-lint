package io.jmix.lint.core.bytecode

import javassist.ClassPool
import javassist.CtClass
import javassist.NotFoundException
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors

/**
 * The module's compiled classes and their dependencies.
 *
 * Rules use this class instead of Javassist directly, so the bytecode library stays an implementation
 * detail that can be replaced. Create one instance per lint run: classes are cached once read.
 */
class ProjectClasses(classesDirs: List<Path>, classpath: List<Path>) {

    private val pool = ClassPool(true).also { pool ->
        classpath.forEach { appendTo(pool, it, first = false) }
        classesDirs.forEach { appendTo(pool, it, first = true) }
    }

    private val cache = HashMap<String, ClassInfo?>()

    /** Binary names of the module's own classes, sorted. */
    val names: List<String> = classesDirs.flatMap(::classNamesIn).distinct().sorted()

    private val nameSet: Set<String> by lazy { names.toHashSet() }

    /** The module's own classes, sorted by name. Classes that can't be read are left out. */
    val projectClasses: List<ClassInfo> by lazy { names.mapNotNull(::find) }

    fun isProjectClass(name: String): Boolean = name in nameSet

    /** A class of the module or of its classpath; null if it can't be found or read. */
    fun find(name: String): ClassInfo? {
        if (cache.containsKey(name)) return cache[name]
        val info = load(name)
        cache[name] = info
        return info
    }

    /** Superclasses of [classInfo], nearest first. Stops at `java.lang.Object` or at a class that can't be found. */
    fun superclasses(classInfo: ClassInfo): List<ClassInfo> {
        val result = mutableListOf<ClassInfo>()
        val seen = hashSetOf(classInfo.name)
        var current = classInfo.superclassName?.let(::find)
        while (current != null && seen.add(current.name)) {
            result += current
            current = current.superclassName?.let(::find)
        }
        return result
    }

    /** True if [classInfo] implements [interfaceName] directly, through a superclass or a superinterface. */
    fun implements(classInfo: ClassInfo, interfaceName: String): Boolean {
        val queue = ArrayDeque<String>()
        (listOf(classInfo) + superclasses(classInfo)).forEach { queue.addAll(it.interfaceNames) }
        val seen = hashSetOf<String>()
        while (queue.isNotEmpty()) {
            val name = queue.removeFirst()
            if (name == interfaceName) return true
            if (seen.add(name)) find(name)?.let { queue.addAll(it.interfaceNames) }
        }
        return false
    }

    fun annotationNames(className: String): Set<String> =
        find(className)?.annotations?.map { it.typeName }?.toSet().orEmpty()

    fun superclassName(className: String): String? = find(className)?.superclassName

    private fun load(name: String): ClassInfo? =
        try {
            ClassInfo(pool.get(name).classFile2)
        } catch (e: NotFoundException) {
            null
        } catch (e: RuntimeException) {
            // A class file Javassist can't read: treat it like a missing class.
            null
        }

    companion object {
        /** Version of the Javassist library actually loaded at runtime. */
        val libraryVersion: String
            get() = CtClass::class.java.getField("version").get(null) as String

        private fun appendTo(pool: ClassPool, path: Path, first: Boolean) {
            try {
                if (first) pool.insertClassPath(path.toString()) else pool.appendClassPath(path.toString())
            } catch (e: NotFoundException) {
                // A classpath entry that doesn't exist (yet) has nothing to contribute.
            }
        }

        private fun classNamesIn(dir: Path): List<String> {
            if (!Files.isDirectory(dir)) return emptyList()
            return Files.walk(dir).use { paths ->
                paths.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".class") }
                    .map { dir.relativize(it).toString().removeSuffix(".class").replace(File.separatorChar, '.') }
                    .filter { !it.endsWith("module-info") && !it.endsWith("package-info") }
                    .collect(Collectors.toList())
            }
        }
    }
}
