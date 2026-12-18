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

package io.jmix.lint.fixtures.reports

import io.jmix.reports.annotation.BandDef
import io.jmix.reports.annotation.ReportDef
import io.jmix.reports.annotation.ReportDelegate
import io.jmix.reports.annotation.TemplateDef

@ReportDef(code = "kotlin")
@TemplateDef(code = "default", filePath = "a.xlsx")
@BandDef(name = "Root", root = true)
@BandDef(name = "Lines", parent = "Missing") // expect: JmixDesignTimeReports
class KotlinReport {
    @ReportDelegate
    fun delegate(argument: String): Any = argument // expect: JmixDesignTimeReports
}
