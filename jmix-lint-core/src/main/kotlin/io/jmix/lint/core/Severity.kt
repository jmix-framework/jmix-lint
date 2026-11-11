package io.jmix.lint.core

enum class Severity {
    INFO,
    WARNING,
    ERROR;

    val sarifLevel: String
        get() = when (this) {
            INFO -> "note"
            WARNING -> "warning"
            ERROR -> "error"
        }
}
