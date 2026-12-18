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

package io.jmix.lint.core.rules.code

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.FieldInfo
import io.jmix.lint.core.bytecode.FieldStore
import io.jmix.lint.core.bytecode.MethodCall
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Injection
import io.jmix.lint.core.source.DeclarationKind

/**
 * Port of Studio's `ReassignmentInjectVariableInspection`: an assignment to a field of a reference type
 * that the container injects (Studio's `SpringUtils.isInjected`).
 */
class ReassignmentInjectVariableRule : Rule {

    override val info = RuleInfo(
        id = "JmixReassignmentInjectVariable",
        name = "Manual assignment to injected field",
        description = "Reports an assignment to a field that the container injects: one annotated with " +
            "@Autowired, @Inject, @Named, @Resource, @PersistenceContext or @ViewComponent. The assigned value " +
            "replaces the injected one.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        val injected = HashMap<Pair<String, String>, FieldInfo?>()
        fun injectedField(ownerName: String, fieldName: String): FieldInfo? =
            injected.getOrPut(ownerName to fieldName) { classes.injectedField(ownerName, fieldName) }

        return classes.projectClasses.flatMap { classInfo ->
            classInfo.instructions.mapNotNull { instruction ->
                val field = when (instruction) {
                    is FieldStore -> injectedField(instruction.ownerName, instruction.fieldName)
                        ?.takeUnless { isInitializer(context, instruction, it) || isKotlinAccessor(context, instruction, it) }
                    // A Kotlin property is assigned through its setter, or from a nested class or object through
                    // a synthetic accessor if it is private
                    is MethodCall -> kotlinPropertyName(context, instruction)
                        ?.let { injectedField(instruction.ownerName, it) }
                        ?.takeIf { it.declaringClass.isKotlin }
                    else -> null
                } ?: return@mapNotNull null
                finding(MESSAGE, context.locate(instruction, field.name), "${field.displayName}@${classInfo.displayName}:${instruction.line}")
            }
        }.distinctBy { it.location to it.target }
    }

    /** The field the class or one of its superclasses declares, if a container injects it. */
    private fun ProjectClasses.injectedField(ownerName: String, fieldName: String): FieldInfo? {
        val owner = find(ownerName) ?: return null
        val field = (listOf(owner) + superclasses(owner)).firstNotNullOfOrNull { type -> type.fields.firstOrNull { it.name == fieldName } }
            ?: return null
        val referenceType = !field.isStatic && field.typeName !in PRIMITIVES && !field.typeName.endsWith("[]")
        return field.takeIf { referenceType && it.hasAnnotation(*Injection.FIELD_ANNOTATIONS) }
    }

    /**
     * The store that an initializer compiles to (`= new ArrayList<>()`, even `= null` in Java): it is in a
     * constructor or static initializer, on a line of the field's declaration. Studio reports assignment
     * expressions only, and an initializer isn't one.
     */
    private fun isInitializer(context: LintContext, store: FieldStore, field: FieldInfo): Boolean {
        if (store.methodName != "<init>" && store.methodName != "<clinit>") return false
        if (store.ownerName != field.declaringClass.name || store.declaringClass.name != field.declaringClass.name) return false
        val line = store.line ?: return false
        val declaration = context.sources.declaration(field) ?: return false
        return line in declaration.startLine..declaration.endLine
    }

    /**
     * A store with no assignment in the source: in the setter Kotlin generates for the property, or in the
     * synthetic accessor (`access$setName$p`) through which a nested class or object assigns a private
     * property; the call of the accessor is reported instead. A function named like the setter and written
     * in the source assigns, as in Java.
     */
    private fun isKotlinAccessor(context: LintContext, store: FieldStore, field: FieldInfo): Boolean {
        if (!store.declaringClass.isKotlin) return false
        val property = field.name.replaceFirstChar { it.uppercaseChar() }
        if (store.methodName == "access${'$'}set$property${'$'}p") return true
        if (store.methodName != "set$property") return false
        return !isWrittenFunction(context, store.declaringClass.methods.filter { it.name == store.methodName }, store.line)
    }

    /**
     * The property that a call assigns: `setName(value)` → `name` for the setter Kotlin generates, but not
     * for a function written in the source; `access$setName$p(owner, value)` → `name`.
     */
    private fun kotlinPropertyName(context: LintContext, call: MethodCall): String? {
        ACCESSOR.matchEntire(call.name)?.let { match -> return match.groupValues[1].replaceFirstChar { it.lowercaseChar() } }
        if (!call.name.startsWith("set") || call.name.length < 4 || !call.descriptor.endsWith(")V")) return null
        val owner = context.classes.find(call.ownerName)
        if (owner != null) {
            val called = (listOf(owner) + context.classes.superclasses(owner))
                .firstNotNullOfOrNull { type -> type.methods.firstOrNull { it.name == call.name && it.descriptor == call.descriptor } }
            if (called != null && isWrittenFunction(context, listOf(called), null)) return null
        }
        return call.name.substring(3).replaceFirstChar { it.lowercaseChar() }
    }

    /**
     * True if one of the methods is a function written in the source (not a property accessor), the one
     * whose body holds [line] if it is given. Without the source, the method counts as an accessor.
     */
    private fun isWrittenFunction(context: LintContext, methods: List<MethodInfo>, line: Int?): Boolean =
        methods.mapNotNull { context.sources.declaration(it) }
            .any { it.kind == DeclarationKind.FUNCTION && (line == null || line in it.startLine..it.endLine) }

    private companion object {
        const val MESSAGE = "Assigning value to a field which is assumed to be injected by container"
        val ACCESSOR = Regex("""access\${'$'}set(\w+)\${'$'}p""")
        val PRIMITIVES = setOf("boolean", "byte", "char", "short", "int", "long", "float", "double")
    }
}
