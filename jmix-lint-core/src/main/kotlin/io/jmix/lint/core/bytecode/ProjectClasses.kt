package io.jmix.lint.core.bytecode

import javassist.ClassPool
import javassist.CtClass
import javassist.LoaderClassPath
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
 *
 * Classes are looked up in the module's directories, then in the JDK that runs the lint, then in
 * [classpath]. Nothing else the running JVM has loaded is visible.
 */
class ProjectClasses(classesDirs: List<Path>, classpath: List<Path>) {

    private val pool = ClassPool(false).also { pool ->
        // Not ClassPool(true): its "system path" is the thread's context class loader, which inside Gradle
        // holds Gradle's own classes and those of the build's plugins, and would hide the project's
        // dependencies of the same name.
        pool.appendClassPath(LoaderClassPath(ClassLoader.getPlatformClassLoader()))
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

    /** True if [classInfo] or one of its superclasses or superinterfaces declares a method named [methodName]. */
    fun hasMethod(classInfo: ClassInfo, methodName: String): Boolean {
        val queue = ArrayDeque(listOf(classInfo))
        val seen = hashSetOf(classInfo.name)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (current.methods.any { it.name == methodName }) return true
            (listOfNotNull(current.superclassName) + current.interfaceNames)
                .filter { seen.add(it) }
                .mapNotNull(::find)
                .forEach { queue.addLast(it) }
        }
        return false
    }

    /** True if [classInfo] extends the class [className], directly or through its superclasses. */
    fun extends(classInfo: ClassInfo, className: String): Boolean = superclasses(classInfo).any { it.name == className }

    /** True if [classInfo] is [typeName], or extends or implements it. */
    fun isSubtype(classInfo: ClassInfo, typeName: String): Boolean =
        classInfo.name == typeName || extends(classInfo, typeName) || implements(classInfo, typeName)

    /**
     * Type arguments with which [classInfo] extends or implements [typeName], directly or through generic
     * supertypes. For `CustomerRepository extends JmixDataRepository<Customer, UUID>` and
     * `io.jmix.core.repository.JmixDataRepository` this is `[com.company.Customer, java.util.UUID]`.
     *
     * An argument is null if it is a wildcard or a type variable without a value. The result is null if
     * [typeName] isn't a supertype, and empty if it is used raw.
     */
    fun typeArguments(classInfo: ClassInfo, typeName: String): List<String?>? =
        typeArguments(classInfo, typeName, emptyMap(), hashSetOf(classInfo.name))

    private fun typeArguments(
        classInfo: ClassInfo,
        typeName: String,
        bindings: Map<String, String?>,
        seen: MutableSet<String>,
    ): List<String?>? {
        for (supertype in classInfo.genericSupertypes) {
            val arguments = supertype.arguments.map { argument ->
                when (argument) {
                    is GenericType.TypeArgument.Named -> argument.name
                    is GenericType.TypeArgument.Variable -> bindings[argument.name]
                    GenericType.TypeArgument.Unknown -> null
                }
            }
            if (supertype.name == typeName) return arguments
            if (!seen.add(supertype.name)) continue
            val superclass = find(supertype.name) ?: continue
            val superBindings = superclass.typeParameterNames.withIndex()
                .associate { (index, name) -> name to arguments.getOrNull(index) }
            typeArguments(superclass, typeName, superBindings, seen)?.let { return it }
        }
        return null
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
