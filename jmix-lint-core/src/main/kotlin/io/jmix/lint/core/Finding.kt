package io.jmix.lint.core

/**
 * @property file path relative to the project directory, with `/` separators
 */
data class Location(
    val file: String,
    val line: Int? = null,
    val column: Int? = null,
)

/**
 * @property message the message of the Studio inspection
 * @property target the code element the finding is about, e.g. `com.company.entity.Customer#name`
 * @property hint what the message doesn't say and a fix needs, such as the valid values or full class names
 * (Jmix Lint only: Studio shows the message, and its quick fixes and completion do the rest). Not compared by
 * baselines, so improving a hint doesn't make findings new.
 */
data class Finding(
    val ruleId: String,
    val severity: Severity,
    val message: String,
    val location: Location? = null,
    val target: String? = null,
    val hint: String? = null,
)
