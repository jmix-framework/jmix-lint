package io.jmix.lint.core.bytecode

import javassist.bytecode.AccessFlag
import javassist.bytecode.BadBytecode
import javassist.bytecode.ClassFile
import javassist.bytecode.CodeIterator
import javassist.bytecode.ConstPool
import javassist.bytecode.LineNumberAttribute
import javassist.bytecode.Opcode
import javassist.bytecode.MethodInfo as JavassistMethod

/**
 * An instruction in a method body that rules look for. Lambda bodies compile to synthetic methods of
 * the enclosing class (`lambda$save$0` in Java, `save$lambda$0` in Kotlin), so their instructions
 * belong to that class too.
 */
sealed interface Instruction {
    val declaringClass: ClassInfo

    /** Name of the method that contains the instruction. */
    val methodName: String

    /** Source line, if the class was compiled with line numbers. */
    val line: Int?

    /** Name for reports, e.g. `com.company.CustomerService#save`. */
    val displayName: String
        get() = "${declaringClass.displayName}#$methodName"
}

/** A method call. */
class MethodCall internal constructor(
    override val declaringClass: ClassInfo,
    override val methodName: String,
    override val line: Int?,
    /** Binary name of the class or interface the call names, e.g. `io.jmix.core.DataManager`. */
    val ownerName: String,
    val name: String,
    val descriptor: String,
    /** True if the result is dropped right away, as for a call used as a statement. */
    val isResultDiscarded: Boolean,
) : Instruction {

    /** Parameter types as in source, without generics. */
    val parameterTypeNames: List<String>
        get() = Descriptors.parameterTypeNames(descriptor)

    override fun toString(): String = "$displayName -> $ownerName.$name$descriptor"
}

/** Creation of an object with `new`, as in a constructor call. */
class ObjectCreation internal constructor(
    override val declaringClass: ClassInfo,
    override val methodName: String,
    override val line: Int?,
    /** Binary name of the created class. */
    val className: String,
) : Instruction {
    override fun toString(): String = "$displayName -> new $className"
}

internal object InstructionScanner {

    fun scan(classInfo: ClassInfo, classFile: ClassFile): List<Instruction> {
        val result = mutableListOf<Instruction>()
        classFile.methods.filterIsInstance<JavassistMethod>()
            .filter { it.accessFlags and AccessFlag.BRIDGE == 0 }
            .filter { !(classInfo.isEnhanced && Enhancement.isGeneratedMethod(it)) }
            .forEach { method ->
                try {
                    scanMethod(classInfo, classFile.constPool, method, result)
                } catch (e: BadBytecode) {
                    // A method body Javassist can't read contributes nothing.
                }
            }
        return result
    }

    private fun scanMethod(classInfo: ClassInfo, constPool: ConstPool, method: JavassistMethod, result: MutableList<Instruction>) {
        val code = method.codeAttribute ?: return
        val lines = (code.getAttribute(LineNumberAttribute.tag) as? LineNumberAttribute)?.takeIf { it.tableLength() > 0 }
        val iterator = code.iterator()
        while (iterator.hasNext()) {
            val index = iterator.next()
            val line = lines?.toLineNumber(index)
            when (iterator.byteAt(index)) {
                Opcode.INVOKEVIRTUAL, Opcode.INVOKESPECIAL, Opcode.INVOKESTATIC, Opcode.INVOKEINTERFACE -> {
                    val ref = iterator.u16bitAt(index + 1)
                    val member = memberRef(constPool, ref) ?: continue
                    result += MethodCall(
                        classInfo, method.name, line,
                        ownerName = member.first, name = member.second, descriptor = member.third,
                        isResultDiscarded = isResultDiscarded(iterator),
                    )
                }
                Opcode.NEW -> {
                    val className = constPool.getClassInfo(iterator.u16bitAt(index + 1)) ?: continue
                    result += ObjectCreation(classInfo, method.name, line, className)
                }
            }
        }
    }

    /** Class name, member name and descriptor of a method reference. */
    private fun memberRef(constPool: ConstPool, ref: Int): Triple<String, String, String>? =
        when (constPool.getTag(ref)) {
            ConstPool.CONST_Methodref -> Triple(
                constPool.getMethodrefClassName(ref), constPool.getMethodrefName(ref), constPool.getMethodrefType(ref)
            )
            ConstPool.CONST_InterfaceMethodref -> Triple(
                constPool.getInterfaceMethodrefClassName(ref),
                constPool.getInterfaceMethodrefName(ref),
                constPool.getInterfaceMethodrefType(ref),
            )
            else -> null
        }

    /** The instruction after the call pops its result, possibly after a cast. */
    private fun isResultDiscarded(iterator: CodeIterator): Boolean {
        if (!iterator.hasNext()) return false
        var next = iterator.lookAhead()
        if (iterator.byteAt(next) == Opcode.CHECKCAST) {
            next += 3
            if (next >= iterator.codeLength) return false
        }
        val opcode = iterator.byteAt(next)
        return opcode == Opcode.POP || opcode == Opcode.POP2
    }
}
