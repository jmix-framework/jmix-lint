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

/**
 * The instructions of a method as a reader sees its body: the method's own, and those of the lambdas and
 * anonymous classes written in it, nested ones included. Lambdas compile to synthetic methods of the class
 * and anonymous classes to classes of their own (`Outer$1`, Kotlin's `Outer$method$1`), which the method
 * creates with `new`, or for a Kotlin lambda compiled to a class that captures nothing, reads from the
 * class's static `INSTANCE` field. Method references aren't followed: the method they name has a body of
 * its own.
 */
fun ProjectClasses.bodyInstructions(declaringClass: ClassInfo, methodName: String, methodDescriptor: String): List<Instruction> {
    val result = mutableListOf<Instruction>()
    val methods = ArrayDeque(listOf(MethodRef(declaringClass.name, methodName, methodDescriptor)))
    val seenMethods = hashSetOf<MethodRef>()
    val seenClasses = hashSetOf<String>()
    while (methods.isNotEmpty()) {
        val method = methods.removeFirst()
        if (!seenMethods.add(method)) continue
        val owner = find(method.ownerName) ?: continue
        val instructions = owner.instructions.filter { it.methodName == method.name && it.methodDescriptor == method.descriptor }
        result += instructions
        for (instruction in instructions) {
            when (instruction) {
                is LambdaCreation -> if (instruction.isLambdaBody) methods += instruction.implementation
                is ObjectCreation -> anonymousClassMethods(instruction.className, seenClasses).forEach { methods += it }
                is StaticFieldRead -> if (instruction.fieldName == SINGLETON_FIELD) {
                    anonymousClassMethods(instruction.ownerName, seenClasses).forEach { methods += it }
                }
                else -> {}
            }
        }
    }
    return result
}

/**
 * The method in which a lambda body or a method of an anonymous class is written, as a reader sees it: the method
 * of the project that creates the lambda or the class, followed outwards through nested lambdas and classes. A
 * method that isn't a lambda body or in an anonymous class is its own; so is one whose creator isn't found.
 */
class EnclosingMethods(classes: ProjectClasses) {
    private val lambdaCreators = HashMap<MethodRef, MethodRef>()
    private val classCreators = HashMap<String, MethodRef>()

    init {
        for (classInfo in classes.projectClasses) {
            for (instruction in classInfo.instructions) {
                val here = MethodRef(classInfo.name, instruction.methodName, instruction.methodDescriptor)
                when (instruction) {
                    is LambdaCreation -> if (instruction.isLambdaBody) lambdaCreators.putIfAbsent(instruction.implementation, here)
                    is ObjectCreation -> creates(instruction.className, here)
                    is StaticFieldRead -> if (instruction.fieldName == SINGLETON_FIELD) creates(instruction.ownerName, here)
                    else -> {}
                }
            }
        }
    }

    private fun creates(className: String, creator: MethodRef) {
        if (isAnonymousClass(className) && className != creator.ownerName) classCreators.putIfAbsent(className, creator)
    }

    fun of(method: MethodRef): MethodRef {
        var current = method
        val seen = hashSetOf<MethodRef>()
        while (seen.add(current)) {
            current = lambdaCreators[current] ?: classCreators[current.ownerName] ?: return current
        }
        return current
    }
}

/** The methods with a body of [className] if it is an anonymous class of the project not seen yet; else none. */
private fun ProjectClasses.anonymousClassMethods(className: String, seenClasses: MutableSet<String>): List<MethodRef> {
    if (!isAnonymousClass(className) || !isProjectClass(className) || !seenClasses.add(className)) return emptyList()
    return find(className)?.instructions
        ?.map { MethodRef(className, it.methodName, it.methodDescriptor) }
        ?.distinct()
        .orEmpty()
}

/** The static field that holds the only instance of a Kotlin lambda compiled to a class that captures nothing. */
private const val SINGLETON_FIELD = "INSTANCE"

/** An anonymous class or object, or a Kotlin lambda compiled to a class: its binary name ends with `$<number>`. */
private fun isAnonymousClass(name: String): Boolean {
    val last = name.substringAfterLast('$', "")
    return last.isNotEmpty() && last.all { it.isDigit() }
}
