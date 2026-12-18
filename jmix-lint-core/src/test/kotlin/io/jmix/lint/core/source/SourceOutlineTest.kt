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

package io.jmix.lint.core.source

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SourceOutlineTest {

    @Test
    fun `Java strings, text blocks, chars and comments don't hide or invent declarations`() {
        val outline = java(
            """
            package com.company;

            import java.util.List;
            import static java.util.Map.entry;

            /** Doc with a class Fake { } inside */
            public class Customer {
                private String s = "class Fake { void m() {} }";
                private String block = ""${'"'}
                    }}} class Fake2 {
                    ""${'"'};
                private char brace = '{';
                // void notAMethod() {
                /* class Fake3 { */
                public void save(String a, List<String> b) {
                    if (a != null) { b.add("}"); }
                }
            }
            """,
        )

        assertEquals(
            """
            TYPE Customer 7:14 (7-18)
              FIELD s 8:20
              FIELD block 9:20
              FIELD brace 12:18
              FUNCTION save 15:17 (2 parameters, 15-17)
            """.trimIndent(),
            render(outline),
        )
        assertEquals(listOf("java.util.List", "java.util.Map.entry"), outline.imports)
        assertEquals("/** Doc with a class Fake { } inside */", outline.type(listOf("Customer"))!!.docComment!!.text)
    }

    @Test
    fun `Java members of every kind`() {
        val outline = java(
            """
            @Entity
            @SuppressWarnings({"unused", "JmixLintRule"})
            public final class Outer<T extends Comparable<T>> extends Base implements Runnable {
                public static final int A = 1, B = 2;
                private Map<String, List<Integer>> map = new HashMap<String, List<Integer>>(), other;
                int[] array = {1, 2}, matrix[];

                static { init(); }
                { instanceInit(); }

                public Outer() { this(1); }
                Outer(int x) { }

                @Override
                public <R> R call(Function<? super T, R> f, int... rest) throws Exception { return null; }

                abstract void abstractMethod();

                public non-sealed interface Inner permits X {
                    default void d() {}
                    record Point(@NotNull int x, int y) implements Inner {
                        Point { }
                    }
                }

                enum Color {
                    RED("r") { void m() {} },
                    @Deprecated GREEN,
                    BLUE;

                    Color() {}
                    Color(String s) {}
                }

                @interface Marker { String value() default ""; }
            }
            """,
        )

        assertEquals(
            """
            TYPE Outer 3:20 (1-36)
              FIELD A 4:29
              FIELD B 4:36
              FIELD map 5:40
              FIELD other 5:84
              FIELD array 6:11
              FIELD matrix 6:27
              CONSTRUCTOR Outer 11:12 (0 parameters, 11-11)
              CONSTRUCTOR Outer 12:5 (1 parameters, 12-12)
              FUNCTION call 15:18 (2 parameters, 14-15)
              FUNCTION abstractMethod 17:19 (0 parameters, 17-17)
              TYPE Inner 19:33 (19-24)
                FUNCTION d 20:22 (0 parameters, 20-20)
                TYPE Point 21:16 (21-23)
                  FIELD x 21:35
                  FIELD y 21:42
                  CONSTRUCTOR Point 22:13 (2 parameters, 22-22)
              TYPE Color 26:10 (26-33)
                FIELD RED 27:9
                FIELD GREEN 28:21
                FIELD BLUE 29:9
                CONSTRUCTOR Color 31:9 (0 parameters, 31-31)
                CONSTRUCTOR Color 32:9 (1 parameters, 32-32)
              TYPE Marker 35:16 (35-35)
                FUNCTION value 35:32 (0 parameters, 35-35)
            """.trimIndent(),
            render(outline),
        )
        val outer = outline.type(listOf("Outer"))!!
        assertEquals(listOf("Entity", "SuppressWarnings"), outer.annotations.map { it.name })
        assertEquals(listOf("unused", "JmixLintRule"), outer.annotations[1].stringArguments)
        assertEquals(listOf("NotNull"), outline.type(listOf("Outer", "Inner", "Point"))!!.children[0].annotations.map { it.name })
        assertEquals(listOf("Deprecated"), outline.type(listOf("Outer", "Color"))!!.children[1].annotations.map { it.name })
    }

    @Test
    fun `Java statement before a line in a method body`() {
        val outline = java(
            """
            class A {
                void m(List<String> list) {
                    //noinspection JmixFirst
                    first();
                    //noinspection JmixCall
                    list.forEach(s -> {
                        //noinspection JmixInner
                        inner(s);
                    });
                    @SuppressWarnings("JmixLocal") String local = compute(
                        list);
                    if (list.isEmpty())
                        //noinspection JmixBranch
                        branch();
                    else
                        other();
                    for (String s : list) loop(s);
                }
            }
            """,
        )
        val method = outline.allDeclarations().first { it.name == "m" }

        fun comment(line: Int) = outline.javaStatement(line, method)?.comment?.text

        assertEquals("//noinspection JmixFirst", comment(4))
        assertEquals("//noinspection JmixCall", comment(6))
        assertEquals("//noinspection JmixInner", comment(8))
        // A line inside a statement belongs to the innermost statement that starts before it
        assertEquals("//noinspection JmixCall", comment(9))
        assertEquals(listOf("JmixLocal"), outline.javaStatement(11, method)!!.annotations.single().stringArguments)
        assertEquals("//noinspection JmixBranch", comment(14))
        assertNull(comment(16))
        assertNull(comment(17))
        assertEquals(method, outline.declarationAt(8))
    }

    @Test
    fun `Java statement around headers, labels and initializers`() {
        val outline = java(
            """
            class A {
                void m(int n) {
                    //noinspection JmixFor
                    for (int i = 0;
                         i < n; i++) {
                        //noinspection JmixBody
                        body(i);
                    }
                    switch (n) {
                        case 1:
                        //noinspection JmixCase
                        one();
                        case 2 ->
                            //noinspection JmixArrow
                            two();
                        default:
                            three();
                    }
                    //noinspection JmixArray
                    int[] values = {
                        first(),
                        second()
                    };
                    run(() -> {
                        lambda();
                    }, new Object() {
                        void anonymous() {}
                    });
                }
            }
            """,
        )
        val method = outline.allDeclarations().first { it.name == "m" }

        fun comment(line: Int) = outline.javaStatement(line, method)?.comment?.text

        assertEquals("//noinspection JmixFor", comment(5))
        assertEquals("//noinspection JmixBody", comment(7))
        assertEquals("//noinspection JmixCase", comment(12))
        assertEquals("//noinspection JmixArrow", comment(15))
        assertNull(comment(17))
        assertEquals("//noinspection JmixArray", comment(22))
        assertNull(comment(25))
    }

    @Test
    fun `Kotlin declarations`() {
        val outline = kotlin(
            """
            @file:Suppress("JmixFileLevel")
            @file:JvmName("Names")

            package com.company

            import io.jmix.core.DataManager
            import java.util.UUID as Id

            /** Doc */
            @JmixEntity
            data class Customer(
                @Id val id: Id,
                var name: String = "a)b",
                notAProperty: Int,
            ) : Base(), Comparable<Customer> {
                val computed: Int
                    get() = name.length

                lateinit var dm: DataManager

                constructor(name: String) : this(Id.randomUUID(), name, 0)

                init { check(name.isNotEmpty()) }

                override fun compareTo(other: Customer): Int =
                    name.compareTo(other.name)

                fun <T> String.ext(block: (T) -> Unit): String {
                    val template = "${'$'}{name.let { "}" }} }"
                    return this
                }

                companion object {
                    const val TABLE = "CUSTOMER"
                    @JvmStatic fun create() = Customer("x")
                }

                enum class Status(val id: String) {
                    ACTIVE("a"), INACTIVE("i") {
                        override fun toString() = "x"
                    };

                    fun label() = id
                }

                object Holder
                fun interface Callback { fun call() }
                inner class Nested
            }

            typealias Customers = List<Customer>

            val `top level` = 1
            fun main() {}
            """,
        )

        assertEquals(
            """
            TYPE Customer 11:12 (10-49)
              FIELD id 12:13
              FIELD name 13:9
              FIELD computed 16:9
              FIELD dm 19:18
              CONSTRUCTOR Customer 21:5 (1 parameters, 21-21)
              FUNCTION compareTo 25:18 (1 parameters, 25-26)
              FUNCTION ext 28:20 (1 parameters, 28-31)
              TYPE Companion 33:15 (33-36)
                FIELD TABLE 34:19
                FUNCTION create 35:24 (0 parameters, 35-35)
              TYPE Status 38:16 (38-44)
                FIELD id 38:27
                FIELD ACTIVE 39:9
                FIELD INACTIVE 39:22
                FUNCTION label 43:13 (0 parameters, 43-43)
              TYPE Holder 46:12 (46-46)
              TYPE Callback 47:19 (47-47)
                FUNCTION call 47:34 (0 parameters, 47-47)
              TYPE Nested 48:17 (48-48)
            FIELD top level 53:5
            FUNCTION main 54:5 (0 parameters, 54-54)
            """.trimIndent(),
            render(outline),
        )
        assertEquals(listOf("Suppress", "JvmName"), outline.fileAnnotations.map { it.name })
        assertEquals(listOf("JmixFileLevel"), outline.fileAnnotations[0].stringArguments)
        assertEquals(listOf("io.jmix.core.DataManager", "java.util.UUID"), outline.imports)
        val customer = outline.type(listOf("Customer"))!!
        assertEquals(listOf("JmixEntity"), customer.annotations.map { it.name })
        assertEquals(listOf("Id"), customer.children[0].annotations.map { it.name })
        assertEquals(customer.children.first { it.name == "computed" }, outline.declarationAt(17))
        assertNotNull(outline.type(listOf("Customer", "Status")))
    }

    @Test
    fun `Kotlin annotations with use-site targets and expression bodies spanning lines`() {
        val outline = kotlin(
            """
            class A {
                @get:Suppress("JmixGetter")
                @field:[Transient Volatile]
                var value: String? = null

                @Suppress("JmixA", "JmixB")
                fun f() = listOf(1, 2)
                    .map { it * 2 }
                    .filter { it > 2 }

                private val lambda: (Int) -> Int = { x ->
                    x + 1
                }

                var counter: Int = 0
                    private set

                val data: Any?
                    @JvmName("data")
                    get() = object : Any() {
                        override fun toString() = "data"
                    }

                fun build() =
                    object : Runnable {
                        override fun run() {}
                    }
            }
            """,
        )

        assertEquals(
            """
            TYPE A 1:7 (1-28)
              FIELD value 4:9
              FUNCTION f 7:9 (0 parameters, 6-9)
              FIELD lambda 11:17
              FIELD counter 15:9
              FIELD data 18:9
              FUNCTION build 24:9 (0 parameters, 24-27)
            """.trimIndent(),
            render(outline),
        )
        val value = outline.allDeclarations().first { it.name == "value" }
        assertEquals(listOf("Suppress", "Transient", "Volatile"), value.annotations.map { it.name })
        assertEquals(listOf("get", "field", "field"), value.annotations.map { it.useSiteTarget })
        assertEquals(listOf("JmixGetter"), value.annotations[0].stringArguments)
        assertEquals(listOf("JmixA", "JmixB"), outline.allDeclarations().first { it.name == "f" }.annotations[0].stringArguments)
        fun lines(name: String) = outline.allDeclarations().first { it.name == name }.let { it.startLine to it.endLine }
        assertEquals(11 to 13, lines("lambda"))
        assertEquals(15 to 16, lines("counter"))
        assertEquals(18 to 22, lines("data"))
    }

    private fun java(text: String) = SourceOutline.parse(text.trimIndent(), SourceLanguage.JAVA)

    private fun kotlin(text: String) = SourceOutline.parse(text.trimIndent(), SourceLanguage.KOTLIN)

    private fun render(outline: SourceOutline): String = buildString {
        fun append(declaration: SourceDeclaration) {
            append("  ".repeat(declaration.depth))
            append("${declaration.kind} ${declaration.name} ${declaration.line}:${declaration.column}")
            if (declaration.parameterCount != null) {
                append(" (${declaration.parameterCount} parameters, ${declaration.startLine}-${declaration.endLine})")
            } else if (declaration.kind == DeclarationKind.TYPE) {
                append(" (${declaration.startLine}-${declaration.endLine})")
            }
            append('\n')
            declaration.children.forEach(::append)
        }
        outline.declarations.forEach(::append)
    }.trimEnd()
}
