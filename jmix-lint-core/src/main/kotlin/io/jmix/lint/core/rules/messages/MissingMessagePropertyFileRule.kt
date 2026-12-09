package io.jmix.lint.core.rules.messages

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.moduleMessages

class MissingMessagePropertyFileRule : Rule {

    override val info = RuleInfo(
        id = "MissingMessagePropertyFileInspection",
        name = "Missing message bundle file",
        description = "Reports a message pack listed in @MessageSourceBasenames that lacks a file for a locale " +
            "that other message bundles of the module have.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val messages = context.moduleMessages()
        val locales = messages.bundles.flatMap { it.locales }.toSet()
        return messages.packs.mapNotNull { pack ->
            val bundle = pack.bundle ?: return@mapNotNull null
            val missing = (locales - bundle.locales).sorted()
            if (missing.isEmpty()) return@mapNotNull null
            finding(
                "Missing message property file(s): '${missing.joinToString { "${bundle.name}_$it" }}'.",
                context.locateString(pack.declaringClass, pack.basename),
                "${pack.declaringClass.displayName}#${pack.basename}",
            )
        }.distinctBy { it.message to it.target }
    }
}
