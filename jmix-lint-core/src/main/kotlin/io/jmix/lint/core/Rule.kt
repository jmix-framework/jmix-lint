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
 * @property id the Jmix Studio inspection short name, e.g. `JmixEntityIdMissing`
 * @property name the Jmix Studio inspection display name
 */
data class RuleInfo(
    val id: String,
    val name: String,
    val description: String,
    val defaultSeverity: Severity = Severity.WARNING,
)

interface Rule {
    val info: RuleInfo

    fun check(context: LintContext): List<Finding>
}

fun Rule.finding(
    message: String,
    location: Location? = null,
    target: String? = null,
    severity: Severity = info.defaultSeverity,
    hint: String? = null,
): Finding = Finding(info.id, severity, message, location, target, hint)
