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

import javassist.bytecode.ClassFile
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors
import java.util.zip.ZipFile

/**
 * The classes of the compile classpath, jars and the class directories of other modules, that carry one of
 * [annotations] on the class itself. Rules compare the module's own classes with them, as Studio compares a
 * file with its module's dependencies and libraries (IntelliJ's resolve scope).
 *
 * Each class file's constant pool is read first, with the names of the class and its superclass; only a class whose
 * pool names one of the annotations is parsed. [projectEntries] are the classpath entries that are other modules
 * of the same Gradle build, and [projectModules] names the module of each, as far as it is known.
 */
class ClasspathIndex(
    private val classpath: List<Path>,
    projectEntries: Collection<Path>,
    private val annotations: Set<String>,
    projectModules: Map<Path, String> = emptyMap(),
) {

    /**
     * A class of the classpath and its entry. For a class of another module of the build, [module] names that
     * module (the entry itself if it isn't known); null for a library.
     */
    data class IndexedClass(val name: String, val entry: Path, val module: String?) {
        val inProjectModule: Boolean
            get() = module != null
    }

    private val projectEntries: Set<Path> = projectEntries.map(::normalize).toSet()
    private val projectModules: Map<Path, String> = projectModules.mapKeys { normalize(it.key) }

    private class Index(val byAnnotation: Map<String, List<IndexedClass>>, val classes: Map<String, IndexedClass>, val subclasses: Map<String, List<String>>)

    private val index: Index by lazy { build() }

    /** What the scan found and how long it took, once a rule has used the index; null before. */
    var summary: String? = null
        private set

    /** Classes annotated with [annotation], in classpath order; one per class name, the first found. */
    fun annotatedWith(annotation: String): List<IndexedClass> {
        require(annotation in annotations) { "$annotation isn't indexed" }
        return index.byAnnotation[annotation].orEmpty()
    }

    /** The classes of the classpath that extend [className], directly or through other classes of the classpath. */
    fun subclassesOf(className: String): List<IndexedClass> {
        val result = mutableListOf<IndexedClass>()
        val queue = ArrayDeque(listOf(className))
        val seen = hashSetOf(className)
        while (queue.isNotEmpty()) {
            for (subclass in index.subclasses[queue.removeFirst()].orEmpty()) {
                if (!seen.add(subclass)) continue
                index.classes[subclass]?.let(result::add)
                queue += subclass
            }
        }
        return result
    }

    /** A class file of a classpath entry: its name, its superclass and the indexed annotations on it. */
    private class ClassRecord(val name: String, val superclassName: String?, val annotations: List<String>)

    private fun build(): Index {
        val start = System.nanoTime()
        val scanner = ConstantPoolScanner(annotations.map { "L" + it.replace('.', '/') + ";" })
        val paths = classpath.map(::normalize)
        // Entries are read in parallel, then merged in classpath order: the first class of a name wins, as in the pool
        val scans = paths.parallelStream().map { scan(it, scanner) }.collect(Collectors.toList())
        val byAnnotation = LinkedHashMap<String, MutableList<IndexedClass>>()
        val classes = HashMap<String, IndexedClass>()
        val subclasses = HashMap<String, MutableList<String>>()
        for ((path, records) in paths.zip(scans)) {
            val module = if (path in projectEntries) projectModules[path] ?: path.toString() else null
            for (record in records) {
                val indexed = IndexedClass(record.name, path, module)
                if (classes.putIfAbsent(record.name, indexed) != null) continue
                record.superclassName?.let { subclasses.getOrPut(it) { mutableListOf() } += record.name }
                for (annotation in record.annotations) byAnnotation.getOrPut(annotation) { mutableListOf() } += indexed
            }
        }
        summary = "${classes.size} classes in ${classpath.size} classpath entries, " +
            "${byAnnotation.values.sumOf { it.size }} annotated, in ${(System.nanoTime() - start) / 1_000_000} ms"
        return Index(byAnnotation, classes, subclasses)
    }

    private fun scan(entry: Path, scanner: ConstantPoolScanner): List<ClassRecord> {
        val records = mutableListOf<ClassRecord>()
        classFiles(entry) { bytes ->
            // A class file that can't be read contributes nothing, as for the class pool
            val header = try {
                scanner.scan(bytes)
            } catch (e: RuntimeException) {
                null
            } ?: return@classFiles
            val annotationNames = if (header.mentionsAny) {
                try {
                    val classFile = ClassFile(DataInputStream(ByteArrayInputStream(bytes)))
                    Annotations.read(classFile::getAttribute).map { it.typeName }.filter { it in annotations }
                } catch (e: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }
            records += ClassRecord(header.name, header.superclassName, annotationNames)
        }
        return records
    }

    private fun classFiles(entry: Path, action: (ByteArray) -> Unit) {
        try {
            when {
                Files.isDirectory(entry) -> Files.walk(entry).use { paths ->
                    paths.filter { Files.isRegularFile(it) && isClassFile(entry.relativize(it).toString().replace(File.separatorChar, '/')) }
                        .collect(Collectors.toList())
                }.forEach { action(Files.readAllBytes(it)) }
                Files.isRegularFile(entry) -> ZipFile(entry.toFile()).use { zip ->
                    for (zipEntry in zip.entries()) {
                        if (zipEntry.isDirectory || !isClassFile(zipEntry.name)) continue
                        action(zip.getInputStream(zipEntry).use { it.readBytes() })
                    }
                }
            }
        } catch (e: IOException) {
            // An entry that can't be read contributes nothing, as for the class pool.
        }
    }

    /** A class file, not `module-info` or `package-info`, outside `META-INF` (multi-release versions included). */
    private fun isClassFile(path: String): Boolean =
        path.endsWith(".class") && !path.startsWith("META-INF/") &&
            !path.endsWith("module-info.class") && !path.endsWith("package-info.class")

    private fun normalize(path: Path): Path = path.toAbsolutePath().normalize()
}

/**
 * Reads a class file up to the names of the class and its superclass, and tells whether its constant pool holds one
 * of [strings] as a UTF-8 entry: annotation types appear there as descriptors such as
 * `Lio/jmix/core/metamodel/annotation/JmixEntity;`.
 */
internal class ConstantPoolScanner(strings: Collection<String>) {
    private val byLength: Map<Int, List<ByteArray>> = strings.map { it.toByteArray(Charsets.UTF_8) }.groupBy { it.size }

    /** The class and superclass names, with `.` separators, and whether the pool holds one of the strings. */
    class Header(val name: String, val superclassName: String?, val mentionsAny: Boolean)

    /** Null if [bytes] isn't a class file that can be read, as one cut short. */
    fun scan(bytes: ByteArray): Header? {
        if (bytes.size < 10 || u4(bytes, 0) != MAGIC) return null
        val count = u2(bytes, 8)
        // Offset of each UTF-8 entry's length, and the UTF-8 index of each class entry
        val utf8Offsets = IntArray(count)
        val classNames = IntArray(count)
        var mentions = false
        var position = 10
        var index = 1
        while (index < count) {
            if (position >= bytes.size) return null
            val tag = bytes[position].toInt() and 0xFF
            position += 1
            when (tag) {
                UTF8 -> {
                    if (position + 2 > bytes.size) return null
                    val length = u2(bytes, position)
                    utf8Offsets[index] = position
                    position += 2
                    if (position + length > bytes.size) return null
                    if (!mentions) byLength[length]?.let { candidates -> mentions = candidates.any { matches(bytes, position, it) } }
                    position += length
                }
                CLASS -> {
                    if (position + 2 > bytes.size) return null
                    classNames[index] = u2(bytes, position)
                    position += 2
                }
                INTEGER, FLOAT -> position += 4
                LONG, DOUBLE -> {
                    position += 8
                    index++
                }
                STRING, METHOD_TYPE, MODULE, PACKAGE -> position += 2
                FIELD_REF, METHOD_REF, INTERFACE_METHOD_REF, NAME_AND_TYPE, DYNAMIC, INVOKE_DYNAMIC -> position += 4
                METHOD_HANDLE -> position += 3
                else -> return null
            }
            index++
        }
        // access_flags, this_class, super_class
        if (position + 6 > bytes.size) return null
        fun className(classIndex: Int): String? {
            if (classIndex <= 0 || classIndex >= count) return null
            val utf8 = classNames[classIndex].takeIf { it in 1 until count } ?: return null
            val offset = utf8Offsets[utf8].takeIf { it > 0 } ?: return null
            return String(bytes, offset + 2, u2(bytes, offset), Charsets.UTF_8).replace('/', '.')
        }
        val name = className(u2(bytes, position + 2)) ?: return null
        return Header(name, className(u2(bytes, position + 4)), mentions)
    }

    private fun matches(bytes: ByteArray, offset: Int, candidate: ByteArray): Boolean {
        for (i in candidate.indices) if (bytes[offset + i] != candidate[i]) return false
        return true
    }

    private fun u2(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

    private fun u4(bytes: ByteArray, offset: Int): Int = (u2(bytes, offset) shl 16) or u2(bytes, offset + 2)

    private companion object {
        const val MAGIC = 0xCAFEBABE.toInt()
        const val UTF8 = 1
        const val INTEGER = 3
        const val FLOAT = 4
        const val LONG = 5
        const val DOUBLE = 6
        const val CLASS = 7
        const val STRING = 8
        const val FIELD_REF = 9
        const val METHOD_REF = 10
        const val INTERFACE_METHOD_REF = 11
        const val NAME_AND_TYPE = 12
        const val METHOD_HANDLE = 15
        const val METHOD_TYPE = 16
        const val DYNAMIC = 17
        const val INVOKE_DYNAMIC = 18
        const val MODULE = 19
        const val PACKAGE = 20
    }
}
