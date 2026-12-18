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

import javassist.bytecode.AccessFlag
import javassist.bytecode.AnnotationDefaultAttribute
import javassist.bytecode.AnnotationsAttribute
import javassist.bytecode.AttributeInfo
import javassist.bytecode.BadBytecode
import javassist.bytecode.ClassFile
import javassist.bytecode.ConstPool
import javassist.bytecode.Descriptor
import javassist.bytecode.LineNumberAttribute
import javassist.bytecode.LocalVariableAttribute
import javassist.bytecode.ParameterAnnotationsAttribute
import javassist.bytecode.SignatureAttribute
import javassist.bytecode.SourceFileAttribute
import javassist.bytecode.annotation.Annotation
import javassist.bytecode.annotation.AnnotationMemberValue
import javassist.bytecode.annotation.ArrayMemberValue
import javassist.bytecode.annotation.BooleanMemberValue
import javassist.bytecode.annotation.ClassMemberValue
import javassist.bytecode.annotation.EnumMemberValue
import javassist.bytecode.annotation.IntegerMemberValue
import javassist.bytecode.annotation.LongMemberValue
import javassist.bytecode.annotation.MemberValue
import javassist.bytecode.annotation.StringMemberValue
import javassist.bytecode.FieldInfo as JavassistField
import javassist.bytecode.MethodInfo as JavassistMethod

/**
 * A class read from bytecode. Only declared members are listed. Synthetic members are left out, and so
 * are members added by entity enhancement (see [isEnhanced]).
 */
class ClassInfo internal constructor(private val classFile: ClassFile) : Annotated {

    /** Binary name, e.g. `com.company.Outer$Inner`. */
    val name: String = classFile.name

    val superclassName: String? = classFile.superclass?.takeIf { name != OBJECT && it != name }

    val interfaceNames: List<String> = classFile.interfaces.toList()

    /**
     * True if entity enhancement (Jmix or EclipseLink weaving) has changed the class. Entities of other
     * modules and jars are always enhanced; in Jmix 2.x the module's own classes are too, because the
     * `io.jmix` plugin enhances them in place during compilation.
     */
    val isEnhanced: Boolean = interfaceNames.any { it in Enhancement.MARKER_INTERFACES }

    val isInterface: Boolean = classFile.isInterface

    val isEnum: Boolean = classFile.accessFlags and AccessFlag.ENUM != 0

    val isSynthetic: Boolean = classFile.accessFlags and AccessFlag.SYNTHETIC != 0

    val isAbstract: Boolean = classFile.accessFlags and AccessFlag.ABSTRACT != 0

    val isFinal: Boolean = classFile.accessFlags and AccessFlag.FINAL != 0

    /** Name of the source file without directories, e.g. `Customer.kt`. */
    val sourceFileName: String? = (classFile.getAttribute(SourceFileAttribute.tag) as? SourceFileAttribute)?.fileName

    /** The source map of a Kotlin class with inlined code. */
    private val smap: Smap? by lazy {
        classFile.getAttribute(SOURCE_DEBUG_EXTENSION)?.get()?.let { Smap.parse(String(it, Charsets.UTF_8)) }
    }

    /**
     * The line of the source file for a line number of the bytecode. Kotlin numbers inlined code past the
     * end of the file: its line is the line of the call, or null if the source map doesn't give one.
     */
    internal fun sourceLine(line: Int): Int? = smap.let { if (it == null) line else it.sourceLine(line, sourceFileName) }

    /** Compiled from a Kotlin source file. */
    val isKotlin: Boolean
        get() = sourceFileName?.endsWith(".kt") == true

    override val annotations: List<AnnotationInfo> = Annotations.read(classFile::getAttribute)

    val fields: List<FieldInfo> = classFile.fields
        .filterIsInstance<JavassistField>()
        .filter { it.accessFlags and AccessFlag.SYNTHETIC == 0 }
        .filter { !(isEnhanced && Enhancement.isGeneratedField(it)) }
        .map { FieldInfo(this, it) }

    /** Declared methods, without constructors, static initializers, synthetic and bridge methods. */
    val methods: List<MethodInfo> = classFile.methods
        .filterIsInstance<JavassistMethod>()
        .filter { it.accessFlags and (AccessFlag.SYNTHETIC or AccessFlag.BRIDGE) == 0 }
        .filter { it.name != "<init>" && it.name != "<clinit>" }
        .filter { !(isEnhanced && Enhancement.isGeneratedMethod(it)) }
        .map { MethodInfo(this, it) }

    /** Declared constructors, without synthetic ones. */
    val constructors: List<MethodInfo> by lazy {
        classFile.methods
            .filterIsInstance<JavassistMethod>()
            .filter { it.name == "<init>" && it.accessFlags and AccessFlag.SYNTHETIC == 0 }
            .map { MethodInfo(this, it) }
    }

    /**
     * Local variables declared in method bodies, constructors and lambdas included, from the local variable
     * tables (javac writes them with `-g`, the Gradle default, and Kotlin always). Parameters, `this` and
     * variables that compilers add (with `$` in the name) are left out. Methods that entity enhancement
     * added are left out, like in [methods].
     */
    val localVariables: List<LocalVariable> by lazy {
        classFile.methods
            .filterIsInstance<JavassistMethod>()
            .filter { it.accessFlags and AccessFlag.BRIDGE == 0 }
            .filter { !(isEnhanced && Enhancement.isGeneratedMethod(it)) }
            .flatMap { LocalVariable.read(this, it) }
    }

    private val signature: String? = (classFile.getAttribute(SignatureAttribute.tag) as? SignatureAttribute)?.signature

    private val classSignature: SignatureAttribute.ClassSignature? by lazy {
        signature?.let {
            try {
                SignatureAttribute.toClassSignature(it)
            } catch (e: BadBytecode) {
                null
            }
        }
    }

    /**
     * Calls and object creations in all method bodies, constructors and lambdas included. Methods that
     * entity enhancement added are left out, like in [methods].
     */
    val instructions: List<Instruction> by lazy { InstructionScanner.scan(this, classFile) }

    /**
     * Names of the classes the class file refers to anywhere: supertypes, members, method bodies (`Foo.class`
     * literals included). A way to tell library versions apart by what their code uses.
     */
    val referencedClassNames: Set<String> by lazy {
        classFile.constPool.classNames.map { it.replace('/', '.') }.toSet()
    }

    /** The string literals of the class file, such as the messages of the exceptions it throws; another way. */
    val stringConstants: Set<String> by lazy {
        val pool = classFile.constPool
        (1 until pool.size).filter { pool.getTag(it) == ConstPool.CONST_String }.map { pool.getStringInfo(it) }.toSet()
    }

    /** Names of the class's type parameters, e.g. `[T, ID]`. */
    internal val typeParameterNames: List<String> by lazy {
        classSignature?.parameters.orEmpty().map { it.name }
    }

    /**
     * The erasure of each type parameter: the raw class of its first bound, `java.lang.Object` without one, e.g.
     * `{T: com.vaadin.flow.component.ComponentEvent}` for `<T extends ComponentEvent<?>>`.
     */
    internal val typeParameterErasures: Map<String, JvmType> by lazy {
        classSignature?.parameters.orEmpty().associate { parameter ->
            val bound = parameter.classBound ?: parameter.interfaceBound?.firstOrNull()
            parameter.name to ((bound as? SignatureAttribute.ClassType)?.let { JvmType.ClassType(JvmType.binaryName(it)) } ?: JvmType.ClassType(OBJECT))
        }
    }

    /** Superclass and interfaces with their type arguments, as declared. */
    internal val genericSupertypes: List<GenericType> by lazy {
        val classSignature = classSignature
        if (classSignature == null) {
            (listOfNotNull(superclassName) + interfaceNames).map { GenericType(it, emptyList()) }
        } else {
            (listOfNotNull(classSignature.superClass) + classSignature.interfaces).map(GenericType::of)
        }
    }

    /**
     * The superclass and the interfaces with their type arguments, as the class signature declares them; without type
     * arguments if the class has no signature. An interface's superclass, `java.lang.Object`, isn't one.
     */
    internal val genericSupertypeTypes: List<JvmType.ClassType> by lazy {
        val classSignature = classSignature
        if (classSignature == null) {
            (listOfNotNull(superclassName) + interfaceNames).map { JvmType.ClassType(it) }
        } else {
            (listOfNotNull(classSignature.superClass.takeIf { !isInterface }) + classSignature.interfaces)
                .map { JvmType.of(it) as JvmType.ClassType }
                .filter { it.name != name }
        }
    }

    val simpleName: String
        get() = name.substringAfterLast('.').substringAfterLast('$')

    /** Name for reports: binary name with `$` replaced by `.`. */
    val displayName: String
        get() = name.replace('$', '.')

    val packageName: String
        get() = name.substringBeforeLast('.', "")

    /**
     * Type arguments with which this class implements [interfaceName], e.g. `java.lang.String` for
     * `EnumClass<String>`. Empty if the interface isn't implemented directly or isn't generic.
     */
    fun interfaceTypeArguments(interfaceName: String): List<String> {
        val classSignature = signature ?: return emptyList()
        return try {
            SignatureAttribute.toClassSignature(classSignature).interfaces
                .firstOrNull { it.name == interfaceName }
                ?.typeArguments.orEmpty()
                .mapNotNull { argument ->
                    val type = argument.type ?: return@mapNotNull null
                    (type as? SignatureAttribute.ClassType)?.name ?: type.toString()
                }
        } catch (e: BadBytecode) {
            emptyList()
        }
    }

    override fun toString(): String = name

    private companion object {
        const val OBJECT = "java.lang.Object"
        const val SOURCE_DEBUG_EXTENSION = "SourceDebugExtension"
    }
}

/** A field or a method. */
sealed interface MemberInfo : Annotated {
    val declaringClass: ClassInfo
    val name: String
    val isStatic: Boolean

    /** Name for reports, e.g. `com.company.Customer#name`. */
    val displayName: String
        get() = "${declaringClass.displayName}#$name"
}

class FieldInfo internal constructor(override val declaringClass: ClassInfo, field: JavassistField) : MemberInfo {
    override val name: String = field.name

    /** Type name as in source, e.g. `java.lang.String`, `int` or `java.lang.String[]`, without generics. */
    val typeName: String = Descriptor.toClassName(field.descriptor)

    override val isStatic: Boolean = field.accessFlags and AccessFlag.STATIC != 0

    val isPublic: Boolean = field.accessFlags and AccessFlag.PUBLIC != 0

    val isFinal: Boolean = field.accessFlags and AccessFlag.FINAL != 0

    /** The Java `transient` modifier (`@kotlin.jvm.Transient` in Kotlin), not JPA's `@Transient`. */
    val isTransient: Boolean = field.accessFlags and AccessFlag.TRANSIENT != 0

    /** A constant of an enum class. */
    val isEnumConstant: Boolean = field.accessFlags and AccessFlag.ENUM != 0

    private val signature: String? = (field.getAttribute(SignatureAttribute.tag) as? SignatureAttribute)?.signature

    /**
     * Class names of the type arguments of the declared type, e.g. `[com.company.Order]` for
     * `List<Order>`. Null for a wildcard or type variable; empty for a raw or non-generic type.
     */
    val typeArgumentNames: List<String?> by lazy {
        val signature = signature ?: return@lazy emptyList()
        try {
            (SignatureAttribute.toFieldSignature(signature) as? SignatureAttribute.ClassType)
                ?.typeArguments.orEmpty()
                .map { (it.type as? SignatureAttribute.ClassType)?.name }
        } catch (e: BadBytecode) {
            emptyList()
        }
    }

    override val annotations: List<AnnotationInfo> = Annotations.read(field::getAttribute)

    override fun toString(): String = displayName
}

class MethodInfo internal constructor(override val declaringClass: ClassInfo, private val method: JavassistMethod) : MemberInfo {
    override val name: String = method.name

    val descriptor: String = method.descriptor

    override val isStatic: Boolean = method.accessFlags and AccessFlag.STATIC != 0

    val isFinal: Boolean = method.accessFlags and AccessFlag.FINAL != 0

    val isPublic: Boolean = method.accessFlags and AccessFlag.PUBLIC != 0

    val isAbstract: Boolean = method.accessFlags and AccessFlag.ABSTRACT != 0

    val isPrivate: Boolean = method.accessFlags and AccessFlag.PRIVATE != 0

    /** Return type as in source, without generics, e.g. `org.springframework.data.domain.Page` or `void`. */
    val returnTypeName: String = Descriptors.returnTypeName(descriptor)

    /** Parameter types as in source, without generics. */
    val parameterTypeNames: List<String> = Descriptors.parameterTypeNames(descriptor)

    /** True if the declared return type has type arguments, e.g. `Page<Customer>` but not a raw `Page`. */
    val isReturnTypeParameterized: Boolean =
        (method.getAttribute(SignatureAttribute.tag) as? SignatureAttribute)?.signature?.let { signature ->
            try {
                (SignatureAttribute.toMethodSignature(signature).returnType as? SignatureAttribute.ClassType)
                    ?.typeArguments != null
            } catch (e: BadBytecode) {
                false
            }
        } ?: false

    /**
     * Class names of the type arguments of the declared return type, as [FieldInfo.typeArgumentNames]:
     * `[com.company.Order]` for `List<Order>`.
     */
    val returnTypeArgumentNames: List<String?> by lazy {
        val signature = (method.getAttribute(SignatureAttribute.tag) as? SignatureAttribute)?.signature ?: return@lazy emptyList()
        try {
            (SignatureAttribute.toMethodSignature(signature).returnType as? SignatureAttribute.ClassType)
                ?.typeArguments.orEmpty()
                .map { (it.type as? SignatureAttribute.ClassType)?.name }
        } catch (e: BadBytecode) {
            emptyList()
        }
    }

    private val genericSignature: SignatureAttribute.MethodSignature? by lazy {
        (method.getAttribute(SignatureAttribute.tag) as? SignatureAttribute)?.signature?.let { signature ->
            try {
                SignatureAttribute.toMethodSignature(signature)
            } catch (e: BadBytecode) {
                null
            }
        }
    }

    /**
     * Parameter types with their type arguments, as the generic signature declares them; the erased types if there is
     * none, or if it doesn't give one type for each parameter.
     */
    internal val genericParameterTypes: List<JvmType> by lazy {
        genericSignature?.parameterTypes?.takeIf { it.size == parameterTypeNames.size }?.map { JvmType.of(it) }
            ?: parameterTypeNames.map(JvmType::ofErased)
    }

    /** The return type with its type arguments, as [genericParameterTypes]. */
    internal val genericReturnType: JvmType by lazy {
        genericSignature?.returnType?.let { JvmType.of(it) } ?: JvmType.ofErased(returnTypeName)
    }

    override val annotations: List<AnnotationInfo> = Annotations.read(method::getAttribute)

    /**
     * The default value of an annotation's member, as its declaration gives it (`default ...`); null for a member
     * without one or a method that isn't an annotation's member.
     */
    val annotationDefault: Any? by lazy {
        (method.getAttribute(AnnotationDefaultAttribute.tag) as? AnnotationDefaultAttribute)?.defaultValue?.let(Annotations::valueOf)
    }

    /** Annotations of each parameter, in order; empty lists if there are none. */
    val parameterAnnotations: List<List<AnnotationInfo>> by lazy {
        val attributes = listOf(ParameterAnnotationsAttribute.visibleTag, ParameterAnnotationsAttribute.invisibleTag)
            .mapNotNull { method.getAttribute(it) as? ParameterAnnotationsAttribute }
        parameterTypeNames.indices.map { index ->
            attributes.flatMap { attribute -> attribute.annotations.getOrNull(index).orEmpty().map(Annotations::toInfo) }
        }
    }

    /** First line of the method body, if the class was compiled with line numbers. */
    val firstLine: Int? = (method.codeAttribute?.getAttribute(LineNumberAttribute.tag) as? LineNumberAttribute)
        ?.let { table -> (0 until table.tableLength()).minOfOrNull { table.lineNumber(it) } }

    override fun toString(): String = displayName
}

interface Annotated {
    val annotations: List<AnnotationInfo>

    /** The first annotation with one of the given type names. */
    fun annotation(vararg typeNames: String): AnnotationInfo? = annotations.firstOrNull { it.typeName in typeNames }

    fun hasAnnotation(vararg typeNames: String): Boolean = annotation(*typeNames) != null
}

/**
 * An annotation read by name, so its class doesn't have to be loadable. Only explicitly declared
 * members are present: bytecode doesn't store default values ([ProjectClasses.withDefaults] adds them).
 */
class AnnotationInfo internal constructor(val typeName: String, internal val values: Map<String, Any?>) {

    val shortName: String
        get() = typeName.substringAfterLast('.').substringAfterLast('$')

    fun isDeclared(member: String): Boolean = member in values

    fun string(member: String): String? = values[member] as? String

    fun boolean(member: String): Boolean? = values[member] as? Boolean

    /** A `long` or `int` member. */
    fun long(member: String): Long? = (values[member] as? Number)?.toLong()

    /** Name of the enum constant, e.g. `LAZY` for `fetch = FetchType.LAZY`. */
    fun enumConstant(member: String): String? = (values[member] as? EnumConstant)?.name

    /** Binary name of the class, e.g. for `value = Customer.class`. */
    fun className(member: String): String? = (values[member] as? ClassReference)?.name

    /** The classes of a `Class[]` member, or of a single `Class` one. */
    fun classNames(member: String): List<String> = when (val value = values[member]) {
        is List<*> -> value.filterIsInstance<ClassReference>().map { it.name }
        is ClassReference -> listOf(value.name)
        else -> emptyList()
    }

    fun strings(member: String): List<String> = when (val value = values[member]) {
        is List<*> -> value.filterIsInstance<String>()
        is String -> listOf(value)
        else -> emptyList()
    }

    fun annotations(member: String): List<AnnotationInfo> = when (val value = values[member]) {
        is List<*> -> value.filterIsInstance<AnnotationInfo>()
        is AnnotationInfo -> listOf(value)
        else -> emptyList()
    }

    override fun toString(): String = "@$typeName$values"
}

data class EnumConstant(val type: String, val name: String)

data class ClassReference(val name: String)

/** Recognizes what Jmix entity enhancement and EclipseLink weaving add to a class. */
internal object Enhancement {

    val MARKER_INTERFACES = setOf(
        "io.jmix.core.entity.JmixEntityEntryEnhanced",
        "io.jmix.core.entity.JmixSettersEnhanced",
        "org.eclipse.persistence.internal.weaving.PersistenceWeaved",
    )

    private val GENERATED_PREFIXES = listOf("_persistence_", "__", "_jmix")

    fun isGeneratedField(field: JavassistField): Boolean = GENERATED_PREFIXES.any { field.name.startsWith(it) }

    /**
     * Enhancers compile the methods they add (such as `equals()` and `hashCode()`) without line numbers.
     * Methods they only modify, such as setters, keep their line numbers. javac and kotlinc emit line
     * numbers for code written in the source, but kotlinc emits none for the members it generates, such as
     * the `equals()`, `hashCode()`, `toString()`, `copy()` and `componentN()` of a `data class`; those are
     * dropped too.
     */
    fun isGeneratedMethod(method: JavassistMethod): Boolean {
        if (GENERATED_PREFIXES.any { method.name.startsWith(it) }) return true
        val code = method.codeAttribute ?: return false
        return code.getAttribute(LineNumberAttribute.tag) == null
    }
}

internal object Annotations {

    fun read(attribute: (String) -> AttributeInfo?): List<AnnotationInfo> =
        listOf(AnnotationsAttribute.visibleTag, AnnotationsAttribute.invisibleTag)
            .mapNotNull { attribute(it) as? AnnotationsAttribute }
            .flatMap { it.annotations.toList() }
            .map(::toInfo)

    fun toInfo(annotation: Annotation): AnnotationInfo =
        AnnotationInfo(
            annotation.typeName,
            annotation.memberNames.orEmpty().associateWith { valueOf(annotation.getMemberValue(it)) }
        )

    fun valueOf(value: MemberValue?): Any? = when (value) {
        null -> null
        is StringMemberValue -> value.value
        is BooleanMemberValue -> value.value
        is IntegerMemberValue -> value.value
        is LongMemberValue -> value.value
        is EnumMemberValue -> EnumConstant(value.type, value.value)
        is ClassMemberValue -> ClassReference(value.value)
        is ArrayMemberValue -> value.value.orEmpty().map(::valueOf)
        is AnnotationMemberValue -> toInfo(value.value)
        else -> value.toString()
    }
}

/** A supertype as declared in a class signature, e.g. `JmixDataRepository<Customer, UUID>`. */
internal class GenericType(val name: String, val arguments: List<TypeArgument>) {

    sealed interface TypeArgument {
        data class Named(val name: String) : TypeArgument
        data class Variable(val name: String) : TypeArgument
        /** A wildcard. */
        object Unknown : TypeArgument
    }

    companion object {
        fun of(type: SignatureAttribute.ClassType): GenericType =
            GenericType(JvmType.binaryName(type), type.typeArguments.orEmpty().map { argument ->
                val argumentType = argument.type
                when {
                    argument.kind != ' ' || argumentType == null -> TypeArgument.Unknown
                    argumentType is SignatureAttribute.TypeVariable -> TypeArgument.Variable(argumentType.name)
                    argumentType is SignatureAttribute.ClassType -> TypeArgument.Named(JvmType.binaryName(argumentType))
                    else -> TypeArgument.Named(argumentType.toString())
                }
            })
    }
}

/** A local variable of a method body, as the local variable table describes it. */
class LocalVariable internal constructor(
    val declaringClass: ClassInfo,
    val methodName: String,
    val name: String,
    /** The erased type as in source, e.g. `java.util.List` or `int[]`. */
    val typeName: String,
    /** The line of the first assignment, where the variable is declared; null without line numbers. */
    val line: Int?,
) {
    override fun toString(): String = "${declaringClass.displayName}#$methodName: $typeName $name"

    internal companion object {
        fun read(classInfo: ClassInfo, method: JavassistMethod): List<LocalVariable> {
            val code = method.codeAttribute ?: return emptyList()
            val table = code.getAttribute(LocalVariableAttribute.tag) as? LocalVariableAttribute ?: return emptyList()
            val lines = (code.getAttribute(LineNumberAttribute.tag) as? LineNumberAttribute)?.takeIf { it.tableLength() > 0 }
            val parameterSlots = Descriptors.parameterTypeNames(method.descriptor).sumOf { if (it == "long" || it == "double") 2L else 1L }.toInt() +
                if (method.accessFlags and AccessFlag.STATIC == 0) 1 else 0
            return (0 until table.tableLength()).mapNotNull { i ->
                val name = table.variableName(i)
                val startPc = table.startPc(i)
                if (name == "this" || '$' in name || (startPc == 0 && table.index(i) < parameterSlots)) return@mapNotNull null
                // The variable starts after the instruction that stores its first value
                val line = lines?.toLineNumber(maxOf(startPc - 1, 0))?.let(classInfo::sourceLine)
                LocalVariable(classInfo, method.name, name, Descriptor.toClassName(table.descriptor(i)), line)
            }
        }
    }
}

/** Reads JVM method descriptors such as `(Ljava/lang/String;I)V`. */
internal object Descriptors {

    fun returnTypeName(descriptor: String): String =
        Descriptor.toClassName(descriptor.substring(descriptor.indexOf(')') + 1))

    fun parameterTypeNames(descriptor: String): List<String> {
        val result = mutableListOf<String>()
        val end = descriptor.indexOf(')')
        var index = descriptor.indexOf('(') + 1
        while (index in 1 until end) {
            val start = index
            while (descriptor[index] == '[') index++
            index = if (descriptor[index] == 'L') descriptor.indexOf(';', index) + 1 else index + 1
            result += Descriptor.toClassName(descriptor.substring(start, index))
        }
        return result
    }
}
