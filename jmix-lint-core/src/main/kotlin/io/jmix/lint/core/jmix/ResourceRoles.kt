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

package io.jmix.lint.core.jmix

import io.jmix.lint.core.bytecode.AnnotationInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.bytecode.ProjectClasses

/** A design-time resource role: an interface annotated with `@ResourceRole`. */
val ClassInfo.isResourceRole: Boolean
    get() = isInterface && hasAnnotation(Security.RESOURCE_ROLE)

/**
 * A policy annotation on a method of a resource role. [index] is its position among the annotations of its
 * type on the method, as they are written in the source when the annotation is repeated.
 */
class PolicyAnnotation(val method: MethodInfo, val annotation: AnnotationInfo, val typeName: String, val index: Int) {

    /** The values of a string array attribute, without duplicates, as Studio's `RoleParser` reads them. */
    fun values(attribute: String): Set<String> = annotation.strings(attribute).toSet()
}

/**
 * The policy annotations of [typeName] on the role's own methods (Studio's `getPolicyAnnotations`): those
 * written once, then those repeated, which the compiler puts in the `<typeName>Container` annotation.
 */
fun ClassInfo.policyAnnotations(typeName: String): List<PolicyAnnotation> {
    val single = methods.mapNotNull { method -> method.annotation(typeName)?.let { PolicyAnnotation(method, it, typeName, 0) } }
    val repeated = methods.flatMap { method ->
        method.annotation(typeName + "Container")?.annotations("value").orEmpty()
            .mapIndexed { index, annotation -> PolicyAnnotation(method, annotation, typeName, index) }
    }
    return single + repeated
}

/**
 * The policy annotations of the role and of the roles it extends (Studio's `getAllPolicyAnnotations`).
 */
fun ProjectClasses.allPolicyAnnotations(role: ClassInfo, typeName: String): List<PolicyAnnotation> {
    val result = mutableListOf<PolicyAnnotation>()
    val seen = hashSetOf<String>()
    fun collect(type: ClassInfo, depth: Int) {
        if (!seen.add(type.name) || depth > MAX_INHERITANCE_DEPTH) return
        result += type.policyAnnotations(typeName)
        type.interfaceNames.mapNotNull(::find).forEach { collect(it, depth + 1) }
    }
    collect(role, 0)
    return result
}
