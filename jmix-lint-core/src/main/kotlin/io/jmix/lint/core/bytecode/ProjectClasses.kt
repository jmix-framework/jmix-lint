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

    private val annotationDefaults = HashMap<String, Map<String, Any?>>()

    /**
     * The annotation with the default values its declaration gives the members it doesn't set, in nested annotations
     * too, as a compiler sees them (bytecode stores only the members that are set). Without the annotation's class
     * on the classpath only the members that are set are known.
     */
    fun withDefaults(annotation: AnnotationInfo): AnnotationInfo {
        val defaults = annotationDefaults.getOrPut(annotation.typeName) {
            find(annotation.typeName)?.methods?.mapNotNull { method -> method.annotationDefault?.let { method.name to it } }?.toMap()
                .orEmpty()
        }
        val values = (defaults + annotation.values).mapValues { (_, value) -> withNestedDefaults(value) }
        return AnnotationInfo(annotation.typeName, values)
    }

    private fun withNestedDefaults(value: Any?): Any? = when (value) {
        is AnnotationInfo -> withDefaults(value)
        is List<*> -> value.map(::withNestedDefaults)
        else -> value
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

    /**
     * [classInfo] and the classes and interfaces it extends or implements, directly or not, each once, with the values
     * of their type variables: in terms of [bindings], the values of [classInfo]'s own type variables, else of those
     * variables themselves, as Studio's `TypeConversionUtil.getSuperClassSubstitutor` gives them. [classInfo] comes
     * first, then each supertype before the supertypes of its own, the superclass before the interfaces. A raw
     * supertype leaves its type variables unbound, and a class that isn't on the classpath isn't followed.
     */
    internal fun hierarchy(classInfo: ClassInfo, bindings: Map<String, JvmType> = emptyMap()): List<HierarchyClass> {
        val result = LinkedHashMap<String, HierarchyClass>()
        fun visit(current: ClassInfo, currentBindings: Map<String, JvmType>) {
            if (current.name in result) return
            result[current.name] = HierarchyClass(current, currentBindings)
            for (supertype in current.genericSupertypeTypes) {
                val superclass = find(supertype.name) ?: continue
                val arguments = supertype.arguments.map { it.substitute(currentBindings) }
                val parameters = superclass.typeParameterNames
                visit(superclass, if (arguments.size == parameters.size) parameters.zip(arguments).toMap() else emptyMap())
            }
        }
        visit(classInfo, bindings)
        return result.values.toList()
    }

    /**
     * The type as a member of a raw type has it, which Studio makes of a generic class (`PsiElementFactory.createType`)
     * and substitutes with a raw substitutor: a class type with a type variable for a type argument is raw, a class
     * type in a type argument is raw where it has one (`Function<LoadContext<E>, List<E>>` is
     * `Function<LoadContext, List>`, `Consumer<E>` and `Validator<? super V>` are raw), and a type variable is
     * `java.lang.Object`.
     */
    internal fun rawIfGeneric(type: JvmType): JvmType = rawOrNull(type) ?: JvmType.ClassType(OBJECT)

    /** [rawIfGeneric], null for a type variable, which makes the type it is an argument of raw. */
    private fun rawOrNull(type: JvmType): JvmType? = when (type) {
        is JvmType.Variable -> null
        is JvmType.ClassType -> {
            val arguments = type.arguments.map(::rawOrNull)
            if (arguments.any { it == null }) JvmType.ClassType(type.name) else JvmType.ClassType(type.name, arguments.filterNotNull())
        }
        // A wildcard bounded by a type variable makes the type raw as the variable does: `Validator<? super V>`
        is JvmType.Wildcard -> if (type.bound == null) type else rawOrNull(type.bound)?.let { JvmType.Wildcard(it, type.isLower) }
        is JvmType.ArrayType -> JvmType.ArrayType(rawOrNull(type.component) ?: JvmType.ClassType(OBJECT))
        is JvmType.Primitive -> type
    }

    /** The values of the type variables of the class of [type] that its type arguments give; empty for a raw type. */
    internal fun bindings(classInfo: ClassInfo, type: JvmType.ClassType): Map<String, JvmType> {
        val parameters = classInfo.typeParameterNames
        return if (type.arguments.size == parameters.size) parameters.zip(type.arguments).toMap() else emptyMap()
    }

    /**
     * True if [type] is an interface whose abstract methods, those of its superinterfaces included, have one name, as
     * Studio's `InstalledMethodsUtils.isFunctionalInterface` counts them. False if it isn't on the classpath.
     */
    internal fun isFunctionalInterface(type: JvmType): Boolean {
        val interfaceInfo = type.rawName?.let(::find)?.takeIf { it.isInterface } ?: return false
        return hierarchy(interfaceInfo).flatMap { it.classInfo.methods }.filter { it.isAbstract }.map { it.name }.distinct().size == 1
    }

    /**
     * The parameter types of the abstract method of a functional interface [type], with the type's arguments put in,
     * as Studio's `FlowComponentLibrary.extractSamSignature` takes them: `[Button]` for
     * `SerializableFunction<Button, String>`, `[String]` for `Validator<? super String>`. Null if the type isn't a
     * class type on the classpath with an abstract method.
     */
    internal fun functionalParameterTypes(type: JvmType): List<JvmType>? {
        if (type !is JvmType.ClassType) return null
        val interfaceInfo = find(type.name) ?: return null
        // A raw type's type variables are erased, as for Studio's raw substitutor: `Object` for a raw `Consumer`. A
        // wildcard is its bound, as Java parameterizes the type of a lambda (JLS 9.9): `String` for
        // `Validator<? super String>`, the type variable's erasure for `?`
        val erasures = interfaceInfo.typeParameterErasures
        val bindings = if (type.arguments.isEmpty()) erasures else bindings(interfaceInfo, type).mapValues { (name, argument) ->
            if (argument is JvmType.Wildcard) argument.bound ?: erasures[name] ?: JvmType.ClassType(OBJECT) else argument
        }
        return hierarchy(interfaceInfo, bindings).firstNotNullOfOrNull { ancestor ->
            ancestor.classInfo.methods.firstOrNull { it.isAbstract }?.genericParameterTypes?.map { it.substitute(ancestor.bindings) }
        }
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

private const val OBJECT = "java.lang.Object"
