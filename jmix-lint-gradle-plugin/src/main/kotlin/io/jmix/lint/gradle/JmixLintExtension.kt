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

package io.jmix.lint.gradle

import io.jmix.lint.core.Severity
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty

abstract class JmixLintExtension {

    /**
     * Findings at or above this severity fail the build. The Gradle property `jmixLint.failOnSeverity` (`INFO`,
     * `WARNING` or `ERROR`, in any case) takes precedence. Default: [Severity.ERROR].
     */
    abstract val failOnSeverity: Property<Severity>

    /**
     * Report findings without failing the build; `jmixLint` then warns how many findings are at or above
     * [failOnSeverity]. The Gradle property `jmixLint.ignoreFailures` (`true` or `false`) takes precedence.
     * Default: `false`.
     */
    abstract val ignoreFailures: Property<Boolean>

    /**
     * The most findings `jmixLint` prints per module, errors first, then a line with how many more there are of each
     * rule; the reports have all. 0 prints all. The Gradle property `jmixLint.maxPrintedFindings` takes precedence.
     * Default: 50.
     */
    abstract val maxPrintedFindings: Property<Int>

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

    /**
     * The baseline file: `jmixLint` reports the findings it records apart and reports and fails only on the
     * others, the new ones. `jmixLintBaseline` writes it. The Gradle property `jmixLint.baseline` (a path relative to
     * the module's directory) takes precedence, e.g. for an agent's own baseline. A file that one of them sets must
     * exist.
     *
     * Default: `jmix-lint-baseline.json` in the module's directory, used if it exists.
     */
    abstract val baseline: RegularFileProperty

    /**
     * The included builds whose modules `jmixLintAll` checks, by name, in the root project of a composite. Each must
     * apply the plugin to its root project, else Gradle fails with "Task with name 'jmixLintAnalyzeBuild' not found in
     * project ':<build>'". Default: all included builds.
     */
    abstract val includedBuilds: SetProperty<String>

    /** Default: `build/reports/jmix-lint`. */
    abstract val reportsDir: DirectoryProperty

    /**
     * Run `jmixLint` as part of `check` (and so of `build`). Default: `false`, so that new rules in a
     * plugin upgrade can't break builds unexpectedly.
     */
    abstract val runOnCheck: Property<Boolean>
}
