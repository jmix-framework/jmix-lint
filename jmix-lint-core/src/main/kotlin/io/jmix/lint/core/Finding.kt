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
 * @property target the code element the finding is about, e.g. `com.company.entity.Customer#name`
 */
data class Finding(
    val ruleId: String,
    val severity: Severity,
    val message: String,
    val location: Location? = null,
    val target: String? = null,
)
