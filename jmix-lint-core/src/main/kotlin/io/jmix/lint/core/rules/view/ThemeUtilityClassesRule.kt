package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.FlowUi

class ThemeUtilityClassesRule : Rule {

    override val info = RuleInfo(
        id = "JmixFlowThemeUtilityClasses",
        name = "Non-constant CSS class field in @ThemeUtilityClasses",
        description = "Reports string fields of a @ThemeUtilityClasses class that aren't public static final. " +
            "Studio reads CSS class names from constants only, so such a field is ignored in completion and the designer.",
        defaultSeverity = Severity.INFO,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            .filter { it.hasAnnotation(*FlowUi.THEME_UTILITY_CLASSES) }
            .flatMap { it.fields }
            .filter { isCharSequence(classes, it.typeName) }
            .filter { !(it.isPublic && it.isStatic && it.isFinal) }
            .map { finding("Non-constant field will not be resolved as CSS class by Studio", context.locate(it), it.displayName) }
    }

    private fun isCharSequence(classes: ProjectClasses, typeName: String): Boolean =
        typeName == CHAR_SEQUENCE || typeName == "java.lang.String" ||
            classes.find(typeName)?.let { classes.implements(it, CHAR_SEQUENCE) } == true

    private companion object {
        const val CHAR_SEQUENCE = "java.lang.CharSequence"
    }
}
