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
import javassist.bytecode.BadBytecode
import javassist.bytecode.ClassFile
import javassist.bytecode.CodeAttribute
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

    /** Descriptor of the method that contains the instruction, e.g. `(Ljava/lang/String;)V`. */
    val methodDescriptor: String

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
    override val methodDescriptor: String,
    override val line: Int?,
    /** Binary name of the class or interface the call names, e.g. `io.jmix.core.DataManager`. */
    val ownerName: String,
    val name: String,
    val descriptor: String,
    /** True if the result is dropped right away, as for a call used as a statement. */
    val isResultDiscarded: Boolean,
    /** Where the object the method is called on comes from; null for a static call or if it isn't known. */
    val receiver: StackValue? = null,
    /** Where each argument comes from, in order; an element is null if it isn't known. Empty if not analysed. */
    val arguments: List<StackValue?> = emptyList(),
) : Instruction {

    /** Parameter types as in source, without generics. */
    val parameterTypeNames: List<String>
        get() = Descriptors.parameterTypeNames(descriptor)

    override fun toString(): String = "$displayName -> $ownerName.$name$descriptor"
}

/**
 * A store into an instance field (`putfield`), as in a field initializer or an assignment.
 *
 * [valueSource] tells where the stored value comes from when the instruction right before the store
 * produced it (a cast in between is skipped): a constructor call or a method call. It is null otherwise,
 * for example for a local variable or a parameter, or when a jump leads to the store, as after a
 * conditional expression: the value then has more than one source.
 */
class FieldStore internal constructor(
    override val declaringClass: ClassInfo,
    override val methodName: String,
    override val methodDescriptor: String,
    override val line: Int?,
    /** Binary name of the class that declares the field. */
    val ownerName: String,
    val fieldName: String,
    val valueSource: ValueSource?,
) : Instruction {
    override fun toString(): String = "$displayName -> $ownerName.$fieldName = $valueSource"
}

sealed interface ValueSource {
    /** `new ClassName(...)`. */
    data class Construction(val className: String) : ValueSource

    /** The result of a call to `ownerName.name`. */
    data class CallResult(val ownerName: String, val name: String, val descriptor: String) : ValueSource {
        val returnTypeName: String
            get() = Descriptors.returnTypeName(descriptor)
    }
}

/** Creation of an object with `new`, as in a constructor call. */
class ObjectCreation internal constructor(
    override val declaringClass: ClassInfo,
    override val methodName: String,
    override val methodDescriptor: String,
    override val line: Int?,
    /** Binary name of the created class. */
    val className: String,
) : Instruction {
    override fun toString(): String = "$displayName -> new $className"
}

/**
 * A read of a static field (`getstatic`). Kotlin before 2.0 compiles a lambda that captures nothing to a class
 * with a single instance in its static `INSTANCE` field, which the code reads instead of creating the lambda.
 */
class StaticFieldRead internal constructor(
    override val declaringClass: ClassInfo,
    override val methodName: String,
    override val methodDescriptor: String,
    override val line: Int?,
    /** Binary name of the class the instruction names. */
    val ownerName: String,
    val fieldName: String,
) : Instruction {
    override fun toString(): String = "$displayName -> $ownerName.$fieldName"
}

/**
 * Creation of a lambda or method reference (`invokedynamic` with `LambdaMetafactory`). A lambda's body is a
 * synthetic method of the class, [implementation]; a method reference's is the method it names.
 */
class LambdaCreation internal constructor(
    override val declaringClass: ClassInfo,
    override val methodName: String,
    override val methodDescriptor: String,
    override val line: Int?,
    val implementation: MethodRef,
) : Instruction {
    /** A lambda written in the source, not a method reference: Java's `lambda$...` and Kotlin's `...$lambda...` bodies. */
    val isLambdaBody: Boolean
        get() = implementation.isLambdaBodyIn(declaringClass.name)

    override fun toString(): String = "$displayName -> lambda ${implementation.ownerName}.${implementation.name}"
}

internal object InstructionScanner {

    fun scan(classInfo: ClassInfo, classFile: ClassFile): List<Instruction> {
        val result = mutableListOf<Instruction>()
        classFile.methods.filterIsInstance<JavassistMethod>()
            .filter { it.accessFlags and AccessFlag.BRIDGE == 0 }
            .filter { !(classInfo.isEnhanced && Enhancement.isGeneratedMethod(it)) }
            .forEach { method ->
                try {
                    scanMethod(classInfo, classFile, method, result)
                } catch (e: BadBytecode) {
                    // A method body Javassist can't read contributes nothing.
                }
            }
        return result
    }

    private fun scanMethod(classInfo: ClassInfo, classFile: ClassFile, method: JavassistMethod, result: MutableList<Instruction>) {
        val constPool = classFile.constPool
        val code = method.codeAttribute ?: return
        val lines = (code.getAttribute(LineNumberAttribute.tag) as? LineNumberAttribute)?.takeIf { it.tableLength() > 0 }
        val jumpTargets = jumpTargets(code)
        // What the operand stack holds at each call; nothing if the method can't be analysed
        val frames = try {
            FrameAnalyzer(classFile, method).analyze()
        } catch (e: Exception) {
            null
        }
        val iterator = code.iterator()
        // Start of each instruction read so far, to look at what produced a stored value
        val previous = ArrayList<Int>()
        while (iterator.hasNext()) {
            val index = iterator.next()
            val line = lines?.toLineNumber(index)
            when (iterator.byteAt(index)) {
                Opcode.INVOKEVIRTUAL, Opcode.INVOKESPECIAL, Opcode.INVOKESTATIC, Opcode.INVOKEINTERFACE -> {
                    val ref = iterator.u16bitAt(index + 1)
                    val member = memberRef(constPool, ref) ?: continue
                    val frame = frames?.calls?.get(index)
                    result += MethodCall(
                        classInfo, method.name, method.descriptor, line,
                        ownerName = member.first, name = member.second, descriptor = member.third,
                        isResultDiscarded = isResultDiscarded(iterator),
                        receiver = frame?.receiver,
                        arguments = frame?.arguments.orEmpty(),
                    )
                }
                Opcode.INVOKEDYNAMIC -> {
                    val implementation = frames?.lambdas?.get(index) ?: continue
                    result += LambdaCreation(classInfo, method.name, method.descriptor, line, implementation)
                }
                Opcode.NEW -> {
                    val className = constPool.getClassInfo(iterator.u16bitAt(index + 1)) ?: continue
                    result += ObjectCreation(classInfo, method.name, method.descriptor, line, className)
                }
                Opcode.GETSTATIC -> {
                    val ref = iterator.u16bitAt(index + 1)
                    result += StaticFieldRead(
                        classInfo, method.name, method.descriptor, line,
                        ownerName = constPool.getFieldrefClassName(ref),
                        fieldName = constPool.getFieldrefName(ref),
                    )
                }
                Opcode.PUTFIELD -> {
                    val ref = iterator.u16bitAt(index + 1)
                    result += FieldStore(
                        classInfo, method.name, method.descriptor, line,
                        ownerName = constPool.getFieldrefClassName(ref),
                        fieldName = constPool.getFieldrefName(ref),
                        valueSource = valueSource(iterator, constPool, previous + index, jumpTargets),
                    )
                }
            }
            previous += index
        }
    }

    /**
     * What the instruction before the last one of [instructions] produced, skipping a cast. Null if a jump
     * leads to the last instruction or to that cast.
     */
    private fun valueSource(
        iterator: CodeIterator,
        constPool: ConstPool,
        instructions: List<Int>,
        jumpTargets: Set<Int>,
    ): ValueSource? {
        var position = instructions.size - 1
        if (instructions[position] in jumpTargets) return null
        position--
        if (position >= 0 && iterator.byteAt(instructions[position]) == Opcode.CHECKCAST) {
            if (instructions[position] in jumpTargets) return null
            position--
        }
        val index = instructions.getOrNull(position) ?: return null
        return when (iterator.byteAt(index)) {
            Opcode.INVOKESPECIAL, Opcode.INVOKEVIRTUAL, Opcode.INVOKESTATIC, Opcode.INVOKEINTERFACE -> {
                val (owner, name, descriptor) = memberRef(constPool, iterator.u16bitAt(index + 1)) ?: return null
                // `new X; dup; <arguments>; invokespecial X.<init>` leaves the new X on the stack
                if (name == "<init>") ValueSource.Construction(owner) else ValueSource.CallResult(owner, name, descriptor)
            }
            else -> null
        }
    }

    /** Offsets that a branch, a switch or an exception handler leads to. */
    private fun jumpTargets(code: CodeAttribute): Set<Int> {
        val targets = HashSet<Int>()
        val exceptionTable = code.exceptionTable
        for (i in 0 until exceptionTable.size()) targets += exceptionTable.handlerPc(i)
        val iterator = code.iterator()
        while (iterator.hasNext()) {
            val index = iterator.next()
            when (val opcode = iterator.byteAt(index)) {
                in Opcode.IFEQ..Opcode.JSR, Opcode.IFNULL, Opcode.IFNONNULL -> targets += index + iterator.s16bitAt(index + 1)
                Opcode.GOTO_W, Opcode.JSR_W -> targets += index + iterator.s32bitAt(index + 1)
                Opcode.TABLESWITCH, Opcode.LOOKUPSWITCH -> {
                    // Operands start at the next multiple of 4 after the opcode
                    val operands = (index and 3.inv()) + 4
                    targets += index + iterator.s32bitAt(operands)
                    if (opcode == Opcode.TABLESWITCH) {
                        val count = iterator.s32bitAt(operands + 8) - iterator.s32bitAt(operands + 4) + 1
                        for (i in 0 until count) targets += index + iterator.s32bitAt(operands + 12 + 4 * i)
                    } else {
                        val pairs = iterator.s32bitAt(operands + 4)
                        for (i in 0 until pairs) targets += index + iterator.s32bitAt(operands + 12 + 8 * i)
                    }
                }
            }
        }
        return targets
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
