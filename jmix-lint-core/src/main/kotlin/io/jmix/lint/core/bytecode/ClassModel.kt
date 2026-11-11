package io.jmix.lint.core.bytecode

import javassist.bytecode.AccessFlag
import javassist.bytecode.AnnotationsAttribute
import javassist.bytecode.AttributeInfo
import javassist.bytecode.BadBytecode
import javassist.bytecode.ClassFile
import javassist.bytecode.Descriptor
import javassist.bytecode.LineNumberAttribute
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
class ClassInfo internal constructor(classFile: ClassFile) : Annotated {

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

    /** Name of the source file without directories, e.g. `Customer.kt`. */
    val sourceFileName: String? = (classFile.getAttribute(SourceFileAttribute.tag) as? SourceFileAttribute)?.fileName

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

    private val signature: String? = (classFile.getAttribute(SignatureAttribute.tag) as? SignatureAttribute)?.signature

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

    override val annotations: List<AnnotationInfo> = Annotations.read(field::getAttribute)

    override fun toString(): String = displayName
}

class MethodInfo internal constructor(override val declaringClass: ClassInfo, method: JavassistMethod) : MemberInfo {
    override val name: String = method.name

    val descriptor: String = method.descriptor

    override val isStatic: Boolean = method.accessFlags and AccessFlag.STATIC != 0

    override val annotations: List<AnnotationInfo> = Annotations.read(method::getAttribute)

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
 * members are present: bytecode doesn't store default values.
 */
class AnnotationInfo internal constructor(val typeName: String, private val values: Map<String, Any?>) {

    val shortName: String
        get() = typeName.substringAfterLast('.').substringAfterLast('$')

    fun isDeclared(member: String): Boolean = member in values

    fun string(member: String): String? = values[member] as? String

    fun boolean(member: String): Boolean? = values[member] as? Boolean

    /** Name of the enum constant, e.g. `LAZY` for `fetch = FetchType.LAZY`. */
    fun enumConstant(member: String): String? = (values[member] as? EnumConstant)?.name

    /** Binary name of the class, e.g. for `value = Customer.class`. */
    fun className(member: String): String? = (values[member] as? ClassReference)?.name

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
     * Enhancers compile the methods they add (such as `equals()` and `hashCode()`) without line numbers,
     * while javac and kotlinc always emit them by default. Methods they only modify, such as setters,
     * keep their line numbers.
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

    private fun toInfo(annotation: Annotation): AnnotationInfo =
        AnnotationInfo(
            annotation.typeName,
            annotation.memberNames.orEmpty().associateWith { valueOf(annotation.getMemberValue(it)) }
        )

    private fun valueOf(value: MemberValue?): Any? = when (value) {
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
