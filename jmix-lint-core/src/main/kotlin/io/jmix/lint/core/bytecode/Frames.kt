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

import javassist.bytecode.BootstrapMethodsAttribute
import javassist.bytecode.ClassFile
import javassist.bytecode.CodeAttribute
import javassist.bytecode.CodeIterator
import javassist.bytecode.ConstPool
import javassist.bytecode.Descriptor
import javassist.bytecode.LineNumberAttribute
import javassist.bytecode.LocalVariableAttribute
import javassist.bytecode.Opcode
import javassist.bytecode.MethodInfo as JavassistMethod

/** A method, as a call or a method handle names it. */
data class MethodRef(val ownerName: String, val name: String, val descriptor: String) {
    /**
     * The body of a lambda written in a method of [className], not a method reference: Java's `lambda$...` and
     * Kotlin's `...$lambda...` methods of that class.
     */
    fun isLambdaBodyIn(className: String): Boolean =
        ownerName == className && (name.startsWith("lambda$") || "\$lambda" in name)
}

/**
 * Where a value on the operand stack comes from, as far as the method body shows it. Rules use it for the
 * receiver and the arguments of a call ([MethodCall.receiver], [MethodCall.arguments]).
 */
sealed interface StackValue {
    /** A field read with `getfield` or `getstatic`. */
    data class Field(val ownerName: String, val name: String) : StackValue

    /** A parameter or local variable read with `aload`; [name] from the local variable table, if the class has one. */
    data class Local(val index: Int, val name: String?) : StackValue

    /** An object created with `new ClassName(...)` right there, not stored in a variable first. */
    data class Construction(val className: String, val line: Int?) : StackValue

    /** The result of a method call. */
    data class CallResult(val method: MethodRef) : StackValue

    /** A lambda or method reference created with `invokedynamic`, whose body is [implementation]. */
    data class Lambda(val implementation: MethodRef) : StackValue
}

/**
 * Follows the values on the operand stack through a method body, branches included: what is known at each
 * call about its receiver and arguments, and the lambdas the method creates. A value that comes from more
 * than one place at a join point becomes unknown; `null` from one side doesn't count, as in Kotlin's check
 * of a `lateinit` property. Locals aren't followed: a value read from a variable is that variable.
 */
internal class FrameAnalyzer(private val classFile: ClassFile, private val method: JavassistMethod) {

    class Call(val receiver: StackValue?, val arguments: List<StackValue?>)

    class Result(val calls: Map<Int, Call>, val lambdas: Map<Int, MethodRef>)

    private val constPool: ConstPool = classFile.constPool
    private val code: CodeAttribute? = method.codeAttribute
    private val lines = code?.getAttribute(LineNumberAttribute.tag) as? LineNumberAttribute
    private val variables = code?.getAttribute(LocalVariableAttribute.tag) as? LocalVariableAttribute

    private val calls = HashMap<Int, Call>()
    private val lambdas = HashMap<Int, MethodRef>()

    /** The analysis; null if the method has no body or uses something it doesn't follow, such as `jsr`. */
    fun analyze(): Result? {
        val code = code ?: return null
        val iterator = code.iterator()
        val entries = HashMap<Int, List<Any?>>()
        val worklist = ArrayDeque<Int>()
        entries[0] = emptyList()
        worklist += 0
        val exceptionTable = code.exceptionTable
        for (i in 0 until exceptionTable.size()) {
            val handler = exceptionTable.handlerPc(i)
            if (entries.put(handler, listOf(null)) == null) worklist += handler
        }
        var steps = 0
        while (worklist.isNotEmpty()) {
            if (++steps > MAX_STEPS) return null
            val pc = worklist.removeFirst()
            val stack = entries.getValue(pc).toMutableList()
            val successors = execute(iterator, pc, stack) ?: return null
            for (successor in successors) {
                val known = entries[successor]
                val merged = if (known == null) stack.toList() else merge(known, stack) ?: return null
                if (known != merged) {
                    entries[successor] = merged
                    if (successor !in worklist) worklist += successor
                }
            }
        }
        return Result(calls, lambdas)
    }

    /** Applies the instruction at [pc] to [stack]; returns the offsets that can follow it, or null to give up. */
    private fun execute(iterator: CodeIterator, pc: Int, stack: MutableList<Any?>): List<Int>? {
        iterator.move(pc)
        iterator.next()
        val next = if (iterator.hasNext()) iterator.lookAhead() else null
        val fallThrough = listOfNotNull(next)
        var opcode = iterator.byteAt(pc)
        var wide = false
        if (opcode == Opcode.WIDE) {
            opcode = iterator.byteAt(pc + 1)
            wide = true
        }
        when (opcode) {
            Opcode.ACONST_NULL -> stack += NULL
            Opcode.ALOAD -> stack += local(if (wide) iterator.u16bitAt(pc + 2) else iterator.byteAt(pc + 1), pc)
            in Opcode.ALOAD_0..Opcode.ALOAD_3 -> stack += local(opcode - Opcode.ALOAD_0, pc)
            Opcode.IINC -> {}
            Opcode.GETSTATIC, Opcode.GETFIELD -> {
                val ref = iterator.u16bitAt(pc + 1)
                if (opcode == Opcode.GETFIELD) pop(stack, 1) ?: return null
                push(stack, Descriptor.toClassName(constPool.getFieldrefType(ref))) {
                    StackValue.Field(constPool.getFieldrefClassName(ref), constPool.getFieldrefName(ref))
                }
            }
            Opcode.PUTSTATIC, Opcode.PUTFIELD -> {
                val size = slots(Descriptor.toClassName(constPool.getFieldrefType(iterator.u16bitAt(pc + 1))))
                pop(stack, size + if (opcode == Opcode.PUTFIELD) 1 else 0) ?: return null
            }
            Opcode.NEW -> stack += StackValue.Construction(constPool.getClassInfo(iterator.u16bitAt(pc + 1)), line(pc))
            Opcode.CHECKCAST -> if (stack.isEmpty()) return null
            Opcode.DUP -> dup(stack, 1, 0) ?: return null
            Opcode.DUP_X1 -> dup(stack, 1, 1) ?: return null
            Opcode.DUP_X2 -> dup(stack, 1, 2) ?: return null
            Opcode.DUP2 -> dup(stack, 2, 0) ?: return null
            Opcode.DUP2_X1 -> dup(stack, 2, 1) ?: return null
            Opcode.DUP2_X2 -> dup(stack, 2, 2) ?: return null
            Opcode.SWAP -> {
                if (stack.size < 2) return null
                val top = stack.removeAt(stack.size - 1)
                stack.add(stack.size - 1, top)
            }
            Opcode.INVOKEVIRTUAL, Opcode.INVOKESPECIAL, Opcode.INVOKESTATIC, Opcode.INVOKEINTERFACE -> {
                val method = methodRef(iterator.u16bitAt(pc + 1)) ?: return null
                val arguments = popArguments(stack, method.descriptor) ?: return null
                val receiver = if (opcode == Opcode.INVOKESTATIC) null else (pop(stack, 1) ?: return null).single()
                calls[pc] = Call(known(receiver), arguments)
                push(stack, Descriptors.returnTypeName(method.descriptor)) { StackValue.CallResult(method) }
            }
            Opcode.INVOKEDYNAMIC -> {
                val index = iterator.u16bitAt(pc + 1)
                val nameAndType = constPool.getInvokeDynamicNameAndType(index)
                val descriptor = constPool.getUtf8Info(constPool.getNameAndTypeDescriptor(nameAndType))
                popArguments(stack, descriptor) ?: return null
                val implementation = lambdaImplementation(constPool.getInvokeDynamicBootstrap(index))
                if (implementation != null) lambdas[pc] = implementation
                push(stack, Descriptors.returnTypeName(descriptor)) { implementation?.let(StackValue::Lambda) }
            }
            Opcode.MULTIANEWARRAY -> {
                pop(stack, iterator.byteAt(pc + 3)) ?: return null
                stack += null
            }
            in Opcode.IFEQ..Opcode.IF_ACMPNE, Opcode.IFNULL, Opcode.IFNONNULL -> {
                pop(stack, if (opcode in Opcode.IF_ICMPEQ..Opcode.IF_ACMPNE) 2 else 1) ?: return null
                return fallThrough + (pc + iterator.s16bitAt(pc + 1))
            }
            Opcode.GOTO -> return listOf(pc + iterator.s16bitAt(pc + 1))
            Opcode.GOTO_W -> return listOf(pc + iterator.s32bitAt(pc + 1))
            Opcode.TABLESWITCH, Opcode.LOOKUPSWITCH -> {
                pop(stack, 1) ?: return null
                return switchTargets(iterator, pc, opcode)
            }
            in Opcode.IRETURN..Opcode.RETURN, Opcode.ATHROW -> return emptyList()
            Opcode.JSR, Opcode.JSR_W, Opcode.RET -> return null
            else -> {
                val pops = POPS[opcode]
                val pushes = PUSHES[opcode]
                if (pops < 0 || pushes < 0) return null
                pop(stack, pops) ?: return null
                repeat(pushes) { stack += null }
            }
        }
        return fallThrough
    }

    private fun local(index: Int, pc: Int): StackValue.Local {
        val table = variables ?: return StackValue.Local(index, null)
        for (i in 0 until table.tableLength()) {
            val start = table.startPc(i)
            if (table.index(i) == index && pc >= start && pc <= start + table.codeLength(i)) {
                return StackValue.Local(index, table.variableName(i))
            }
        }
        return StackValue.Local(index, null)
    }

    private fun line(pc: Int): Int? = lines?.takeIf { it.tableLength() > 0 }?.toLineNumber(pc)

    private fun pop(stack: MutableList<Any?>, slots: Int): List<Any?>? {
        if (stack.size < slots) return null
        val popped = stack.subList(stack.size - slots, stack.size).toList()
        repeat(slots) { stack.removeAt(stack.size - 1) }
        return popped
    }

    /** Pops the arguments of a call by its descriptor; the value of each, from its first slot. */
    private fun popArguments(stack: MutableList<Any?>, descriptor: String): List<StackValue?>? {
        val types = Descriptors.parameterTypeNames(descriptor)
        val popped = pop(stack, types.sumOf(::slots)) ?: return null
        var slot = 0
        return types.map { type -> known(popped[slot]).also { slot += slots(type) } }
    }

    private inline fun push(stack: MutableList<Any?>, type: String, value: () -> StackValue?) {
        when {
            type == "void" -> {}
            type == "long" || type == "double" -> { stack += null; stack += null }
            type in PRIMITIVES -> stack += null
            else -> stack += value()
        }
    }

    /** `dup`, `dup_x1`, ...: copies the top [count] slots below the [depth] slots under them. */
    private fun dup(stack: MutableList<Any?>, count: Int, depth: Int): Unit? {
        if (stack.size < count + depth) return null
        val copied = stack.subList(stack.size - count, stack.size).toList()
        stack.addAll(stack.size - count - depth, copied)
        return Unit
    }

    private fun methodRef(ref: Int): MethodRef? = when (constPool.getTag(ref)) {
        ConstPool.CONST_Methodref -> MethodRef(
            constPool.getMethodrefClassName(ref), constPool.getMethodrefName(ref), constPool.getMethodrefType(ref)
        )
        ConstPool.CONST_InterfaceMethodref -> MethodRef(
            constPool.getInterfaceMethodrefClassName(ref),
            constPool.getInterfaceMethodrefName(ref),
            constPool.getInterfaceMethodrefType(ref),
        )
        else -> null
    }

    /** The body of a lambda or method reference that `LambdaMetafactory` makes with this bootstrap method. */
    private fun lambdaImplementation(bootstrapIndex: Int): MethodRef? {
        val attribute = classFile.getAttribute(BootstrapMethodsAttribute.tag) as? BootstrapMethodsAttribute ?: return null
        val bootstrap = attribute.methods.getOrNull(bootstrapIndex) ?: return null
        val factory = methodRef(constPool.getMethodHandleIndex(bootstrap.methodRef)) ?: return null
        if (factory.ownerName != LAMBDA_METAFACTORY) return null
        val handle = bootstrap.arguments.getOrNull(1)?.takeIf { constPool.getTag(it) == ConstPool.CONST_MethodHandle } ?: return null
        return methodRef(constPool.getMethodHandleIndex(handle))
    }

    private fun switchTargets(iterator: CodeIterator, pc: Int, opcode: Int): List<Int> {
        // Operands start at the next multiple of 4 after the opcode
        val operands = (pc and 3.inv()) + 4
        val targets = mutableListOf(pc + iterator.s32bitAt(operands))
        if (opcode == Opcode.TABLESWITCH) {
            val count = iterator.s32bitAt(operands + 8) - iterator.s32bitAt(operands + 4) + 1
            for (i in 0 until count) targets += pc + iterator.s32bitAt(operands + 12 + 4 * i)
        } else {
            val pairs = iterator.s32bitAt(operands + 4)
            for (i in 0 until pairs) targets += pc + iterator.s32bitAt(operands + 12 + 8 * i)
        }
        return targets
    }

    companion object {
        private const val MAX_STEPS = 200_000
        private const val LAMBDA_METAFACTORY = "java.lang.invoke.LambdaMetafactory"
        private val PRIMITIVES = setOf("boolean", "byte", "char", "short", "int", "float")

        /** `aconst_null`: merges into whatever the other branch has. */
        private val NULL = Any()

        private fun known(value: Any?): StackValue? = value as? StackValue

        private fun slots(type: String): Int = if (type == "long" || type == "double") 2 else 1

        private fun merge(a: List<Any?>, b: List<Any?>): List<Any?>? {
            if (a.size != b.size) return null
            return a.indices.map { i ->
                when {
                    a[i] == b[i] -> a[i]
                    a[i] === NULL -> b[i]
                    b[i] === NULL -> a[i]
                    else -> null
                }
            }
        }

        /** Slots that opcodes without special handling pop and push; -1 for those handled elsewhere. */
        private val POPS = IntArray(256) { -1 }
        private val PUSHES = IntArray(256) { -1 }

        private fun define(opcodes: IntRange, pops: Int, pushes: Int) = opcodes.forEach { POPS[it] = pops; PUSHES[it] = pushes }
        private fun define(opcode: Int, pops: Int, pushes: Int) = define(opcode..opcode, pops, pushes)

        init {
            define(Opcode.NOP, 0, 0)
            define(Opcode.ICONST_M1..Opcode.ICONST_5, 0, 1)
            define(Opcode.LCONST_0..Opcode.LCONST_1, 0, 2)
            define(Opcode.FCONST_0..Opcode.FCONST_2, 0, 1)
            define(Opcode.DCONST_0..Opcode.DCONST_1, 0, 2)
            define(Opcode.BIPUSH..Opcode.LDC_W, 0, 1)
            define(Opcode.LDC2_W, 0, 2)
            define(Opcode.ILOAD, 0, 1); define(Opcode.LLOAD, 0, 2); define(Opcode.FLOAD, 0, 1); define(Opcode.DLOAD, 0, 2)
            define(Opcode.ILOAD_0..Opcode.ILOAD_3, 0, 1)
            define(Opcode.LLOAD_0..Opcode.LLOAD_3, 0, 2)
            define(Opcode.FLOAD_0..Opcode.FLOAD_3, 0, 1)
            define(Opcode.DLOAD_0..Opcode.DLOAD_3, 0, 2)
            define(Opcode.IALOAD, 2, 1); define(Opcode.LALOAD, 2, 2); define(Opcode.FALOAD, 2, 1); define(Opcode.DALOAD, 2, 2)
            define(Opcode.AALOAD..Opcode.SALOAD, 2, 1)
            define(Opcode.ISTORE, 1, 0); define(Opcode.LSTORE, 2, 0); define(Opcode.FSTORE, 1, 0); define(Opcode.DSTORE, 2, 0)
            define(Opcode.ASTORE, 1, 0)
            define(Opcode.ISTORE_0..Opcode.ISTORE_3, 1, 0)
            define(Opcode.LSTORE_0..Opcode.LSTORE_3, 2, 0)
            define(Opcode.FSTORE_0..Opcode.FSTORE_3, 1, 0)
            define(Opcode.DSTORE_0..Opcode.DSTORE_3, 2, 0)
            define(Opcode.ASTORE_0..Opcode.ASTORE_3, 1, 0)
            define(Opcode.IASTORE, 3, 0); define(Opcode.LASTORE, 4, 0); define(Opcode.FASTORE, 3, 0); define(Opcode.DASTORE, 4, 0)
            define(Opcode.AASTORE..Opcode.SASTORE, 3, 0)
            define(Opcode.POP, 1, 0); define(Opcode.POP2, 2, 0)
            // iadd, ladd, fadd, dadd, ... through drem
            for (base in listOf(Opcode.IADD, Opcode.ISUB, Opcode.IMUL, Opcode.IDIV, Opcode.IREM)) {
                define(base, 2, 1); define(base + 1, 4, 2); define(base + 2, 2, 1); define(base + 3, 4, 2)
            }
            define(Opcode.INEG, 1, 1); define(Opcode.LNEG, 2, 2); define(Opcode.FNEG, 1, 1); define(Opcode.DNEG, 2, 2)
            define(Opcode.ISHL, 2, 1); define(Opcode.LSHL, 3, 2); define(Opcode.ISHR, 2, 1); define(Opcode.LSHR, 3, 2)
            define(Opcode.IUSHR, 2, 1); define(Opcode.LUSHR, 3, 2)
            define(Opcode.IAND, 2, 1); define(Opcode.LAND, 4, 2); define(Opcode.IOR, 2, 1); define(Opcode.LOR, 4, 2)
            define(Opcode.IXOR, 2, 1); define(Opcode.LXOR, 4, 2)
            define(Opcode.I2L, 1, 2); define(Opcode.I2F, 1, 1); define(Opcode.I2D, 1, 2)
            define(Opcode.L2I, 2, 1); define(Opcode.L2F, 2, 1); define(Opcode.L2D, 2, 2)
            define(Opcode.F2I, 1, 1); define(Opcode.F2L, 1, 2); define(Opcode.F2D, 1, 2)
            define(Opcode.D2I, 2, 1); define(Opcode.D2L, 2, 2); define(Opcode.D2F, 2, 1)
            define(Opcode.I2B..Opcode.I2S, 1, 1)
            define(Opcode.LCMP, 4, 1); define(Opcode.FCMPL, 2, 1); define(Opcode.FCMPG, 2, 1)
            define(Opcode.DCMPL, 4, 1); define(Opcode.DCMPG, 4, 1)
            define(Opcode.NEWARRAY, 1, 1); define(Opcode.ANEWARRAY, 1, 1); define(Opcode.ARRAYLENGTH, 1, 1)
            define(Opcode.INSTANCEOF, 1, 1)
            define(Opcode.MONITORENTER, 1, 0); define(Opcode.MONITOREXIT, 1, 0)
        }
    }
}
