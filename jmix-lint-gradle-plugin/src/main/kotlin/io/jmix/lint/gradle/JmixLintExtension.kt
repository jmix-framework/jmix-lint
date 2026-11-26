package io.jmix.lint.gradle

import io.jmix.lint.core.Severity
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty

abstract class JmixLintExtension {

    /** Findings at or above this severity fail the build. Default: [Severity.ERROR]. */
    abstract val failOnSeverity: Property<Severity>

    /** Report findings without failing the build. Default: `false`. */
    abstract val ignoreFailures: Property<Boolean>

    /** IDs of rules that should not run (Jmix Studio inspection short names). */
    abstract val disabledRules: SetProperty<String>

    /**
     * The longest table, index and column name per data store (the name in `@Store`, `main` by default),
     * e.g. `[main: 0, legacy: 30]`. 0 means no limit. A data store that isn't listed gets 63, Studio's
     * default; Studio's modes are `POSTGRES` = 63, `ORACLE` = 30 and `UNLIMITED` = 0.
     *
     * Default: the root project's value, when the root project applies the plugin; else empty.
     */
    abstract val dbNameLengths: MapProperty<String, Int>

    /** Default: `build/reports/jmix-lint`. */
    abstract val reportsDir: DirectoryProperty

    /**
     * Run `jmixLint` as part of `check` (and so of `build`). Default: `false`, so that new rules in a
     * plugin upgrade can't break builds unexpectedly.
     */
    abstract val runOnCheck: Property<Boolean>
}
