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

package io.jmix.lint.core.rules

import io.jmix.lint.core.rules.RuleFixtures.assertMatchesExpectations
import io.jmix.lint.core.rules.reports.DesignTimeReportsRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReportRulesTest {

    @Test
    fun `invalid report definitions`() {
        val findings = assertMatchesExpectations(DesignTimeReportsRule(), "reports")
        val messages = findings.map { it.message }.toSet()

        // At the value of the attribute that is wrong, as in Studio
        val rootWithParent = findings.single { it.message == "Root @BandDef cannot have a parent attribute" }
        assertEquals(
            """@BandDef(name = "Root", root = true, parent = "Other")""".indexOf("\"Other\"") + 1,
            rootWithParent.location?.column,
        )

        assertEquals(
            setOf(
                "Report code is mandatory; specify a non-empty code attribute on @ReportDef",
                "Report definition class must declare a root @BandDef annotation (with root = true)",
                "Report definition class must declare at least one @TemplateDef annotation",
                "Root @BandDef must be declared before other @BandDef annotations",
                "Parent band Root referenced from @BandDef Header is not defined, or defined below its child",
                "Parent band Root referenced from @BandDef Section is not defined, or defined below its child",
                "Parent band Missing referenced from @BandDef Lines is not defined, or defined below its child",
                "Root @BandDef cannot have a parent attribute",
                "More than one root @BandDef declared in the report",
                "Duplicate band name Header within report definition",
                "Non-root @BandDef Orphan must have a parent attribute",
                "Streaming band Deep must be a first-level band, a direct child of the root band",
                "Streaming band Deep must be horizontal",
                "Streaming band Deep must have exactly one @DataSetDef",
                "Data set of the streaming band Groovy must be of the SQL or JPQL type",
                "A report can have only one @BandDef with streaming = true",
                "Band Cross must be horizontal: a report with a streaming band cannot contain vertical or cross bands",
                "Duplicate template code default within report definition",
                "More than one @TemplateDef with isDefault = true",
                "Duplicate input parameter alias param within report definition",
                "Delegate method must be non-abstract",
                "Delegate method must be public",
                "Delegate method must declare zero arguments",
            ),
            messages,
        )
    }
}
