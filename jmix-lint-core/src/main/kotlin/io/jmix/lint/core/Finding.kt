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
