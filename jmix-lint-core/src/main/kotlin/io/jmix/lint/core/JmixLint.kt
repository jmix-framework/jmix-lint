package io.jmix.lint.core

object JmixLint {
    const val NAME = "jmix-lint"

    val version: String = JmixLint::class.java.`package`?.implementationVersion ?: "dev"
}
