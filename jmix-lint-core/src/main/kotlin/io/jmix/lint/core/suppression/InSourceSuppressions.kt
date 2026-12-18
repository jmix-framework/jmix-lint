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

package io.jmix.lint.core.suppression

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Location
import io.jmix.lint.core.resource.ResourceFile
import io.jmix.lint.core.source.DeclarationKind
import io.jmix.lint.core.source.SourceAnnotation
import io.jmix.lint.core.source.SourceComment
import io.jmix.lint.core.source.SourceOutline
import java.nio.file.Path

/**
 * Why a finding isn't reported.
 *
 * @property kind SARIF suppression kind: `inSource` for a marker in the file of the finding
 * @property marker the comment or annotation that suppresses it, as written
 */
data class Suppression(val kind: String, val marker: String) {
    companion object {
        const val IN_SOURCE = "inSource"
    }
}

data class SuppressedFinding(val finding: Finding, val suppression: Suppression)

/**
 * Finds the markers with which IntelliJ IDEA suppresses an inspection, so that a finding suppressed in
 * the IDE (by Jmix Studio's inspection of the same id) is suppressed here too:
 *
 * - Java: `//noinspection <id>` right before the innermost statement; `@SuppressWarnings("<id>")` on a
 *   local variable or on any enclosing class, method or field; `@noinspection <id>` in the Javadoc of
 *   those; `ALL` instead of the id. Classes annotated with `@Generated` are skipped.
 * - Kotlin: `@Suppress("<id>")` on any enclosing declaration, or `@file:Suppress("<id>")`. The id is
 *   compared ignoring case.
 * - XML: `<!--suppress <id> -->` between the previous sibling element and the element of the finding, or
 *   before the root element for the whole file.
 * - `.properties`: a comment with `suppress` and `"<id>"` before the property, or one that also contains
 *   `file` before the first property, for the whole file.
 */
internal class InSourceSuppressions(private val context: LintContext) {

    fun find(finding: Finding): Suppression? {
        val location = finding.location ?: return null
        val path = context.resolve(location.file) ?: return null
        val name = path.fileName?.toString() ?: return null
        val marker = when {
            name.endsWith(".java") -> java(path, location, finding.ruleId)
            name.endsWith(".kt") -> kotlin(path, location, finding.ruleId)
            name.endsWith(".xml") -> xml(path, location, finding.ruleId)
            name.endsWith(".properties") -> properties(path, location, finding.ruleId)
            else -> null
        }
        return marker?.let { Suppression(Suppression.IN_SOURCE, it) }
    }

    private fun java(path: Path, location: Location, id: String): String? {
        val outline = context.sources.outline(path) ?: return null
        val line = location.line ?: return null
        val named = location.column?.let { outline.declarationNamedAt(line, it) }
        val declaration = named ?: outline.declarationAt(line) ?: return null
        if (named == null && declaration.kind in FUNCTIONS) {
            outline.javaStatement(line, declaration)?.let { statement ->
                statement.comment?.takeIf { noinspectionMentions(it.text, id) }?.let { return it.text }
                statement.annotations.firstOrNull { suppressWarnings(it, id) }?.let { return marker(it) }
            }
        }
        for (enclosing in declaration.enclosing()) {
            enclosing.docComment?.takeIf { javadocMentions(it, id) }?.let { return it.text }
            enclosing.annotations.firstOrNull { suppressWarnings(it, id) }?.let { return marker(it) }
            enclosing.annotations.firstOrNull { generated(it, outline) }?.let { return marker(it) }
        }
        return null
    }

    private fun kotlin(path: Path, location: Location, id: String): String? {
        val outline = context.sources.outline(path) ?: return null
        val line = location.line
        if (line != null) {
            val declaration = location.column?.let { outline.declarationNamedAt(line, it) } ?: outline.declarationAt(line)
            declaration?.enclosing()?.forEach { enclosing ->
                enclosing.annotations.firstOrNull { kotlinSuppress(it, id) }?.let { return marker(it) }
            }
        }
        return outline.fileAnnotations.firstOrNull { kotlinSuppress(it, id) }?.let(::marker)
    }

    private fun xml(path: Path, location: Location, id: String): String? {
        val document = context.resources.xml(resourceFile(path)) ?: return null
        val element = location.line?.let { document.elementAt(it, location.column) }
        return (element?.precedingComments.orEmpty() + document.prologComments)
            .firstOrNull { xmlCommentMentions("<!--$it-->", id) }
            ?.let { "<!--$it-->" }
    }

    private fun properties(path: Path, location: Location, id: String): String? {
        val document = context.resources.properties(resourceFile(path))
        val quoted = "\"$id\""
        location.line?.let(document::entryAt)?.precedingComments
            ?.firstOrNull { "suppress" in it && quoted in it }
            ?.let { return it }
        return document.leadingComments.firstOrNull { "suppress" in it && quoted in it && "file" in it }
    }

    private fun resourceFile(path: Path): ResourceFile {
        val normalized = path.toAbsolutePath().normalize()
        return context.resources.files.firstOrNull { it.path.toAbsolutePath().normalize() == normalized }
            ?: ResourceFile(normalized.parent, normalized)
    }

    private fun suppressWarnings(annotation: SourceAnnotation, id: String): Boolean =
        annotation.name in SUPPRESS_WARNINGS && annotation.stringArguments.any { idListMentions(it, id) }

    private fun kotlinSuppress(annotation: SourceAnnotation, id: String): Boolean =
        annotation.name in SUPPRESS && annotation.stringArguments.any { it.equals(id, ignoreCase = true) }

    /** `javax.annotation.Generated` or `javax.annotation.processing.Generated`, by name or by import. */
    private fun generated(annotation: SourceAnnotation, outline: SourceOutline): Boolean = when (annotation.name) {
        in GENERATED -> true
        "Generated" -> outline.imports.any { it in GENERATED || it in GENERATED_PACKAGES }
        else -> false
    }

    private fun marker(annotation: SourceAnnotation): String {
        val target = annotation.useSiteTarget?.let { "$it:" }.orEmpty()
        val arguments = annotation.stringArguments.joinToString(", ") { "\"$it\"" }
        return "@$target${annotation.name}" + if (arguments.isEmpty()) "" else "($arguments)"
    }

    companion object {
        private val FUNCTIONS = setOf(DeclarationKind.FUNCTION, DeclarationKind.CONSTRUCTOR)
        private val SUPPRESS_WARNINGS = setOf("SuppressWarnings", "java.lang.SuppressWarnings")
        private val SUPPRESS = setOf("Suppress", "kotlin.Suppress")
        private val GENERATED = setOf("javax.annotation.Generated", "javax.annotation.processing.Generated")
        private val GENERATED_PACKAGES = setOf("javax.annotation.*", "javax.annotation.processing.*")

        private const val ID = "[a-zA-Z_0-9.-]+"
        private val NOINSPECTION = Regex("""//\s*noinspection\s+($ID(\s*,\s*$ID)*)\s*\w*.*""")
        private val JAVADOC_NOINSPECTION = Regex("""@noinspection\b(.*?)(?=\n\s*@|\z)""", RegexOption.DOT_MATCHES_ALL)

        /** IntelliJ's `SuppressionUtil.isInspectionToolIdMentioned`: ids separated by `[`, `]`, `,` or spaces. */
        fun idListMentions(ids: String, id: String): Boolean =
            ids.split('[', ']', ',', ' ').map { it.trim() }.any { it == id || it.equals("ALL", ignoreCase = true) }

        fun noinspectionMentions(comment: String, id: String): Boolean =
            NOINSPECTION.matchEntire(comment)?.let { idListMentions(it.groupValues[1], id) } == true

        /** The first `@noinspection` tag of the Javadoc mentions the id. */
        fun javadocMentions(comment: SourceComment, id: String): Boolean {
            val text = comment.text.removePrefix("/**").removeSuffix("*/").lines()
                .joinToString("\n") { it.trimStart().removePrefix("*") }
            val data = JAVADOC_NOINSPECTION.find(text)?.groupValues?.get(1) ?: return false
            return data.split(Regex("""\s+""")).any { idListMentions(it, id) }
        }

        /** IntelliJ's `DefaultXmlSuppressionProvider`: the comment contains `<!--suppress ` and the id as a word. */
        fun xmlCommentMentions(comment: String, id: String): Boolean {
            if ("<!--suppress " !in comment) return false
            val words = Regex("""[\p{javaJavaIdentifierPart}]+""").findAll(comment).map { it.value }.toSet()
            return id in words || "ALL" in words
        }
    }
}
