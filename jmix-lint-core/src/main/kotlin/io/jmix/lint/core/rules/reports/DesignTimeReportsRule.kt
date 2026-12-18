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

package io.jmix.lint.core.rules.reports

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Location
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.bytecode.AnnotationInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Reports
import io.jmix.lint.core.jmix.scopeClasses

/**
 * Port of Studio's `DesignTimeReportsInspection`, which follows Jmix's `AnnotatedReportBuilderImpl` and
 * `StreamingReportValidator`. A report code must also be unique among the `@ReportDef` classes of the module and
 * of its compile classpath (the modules it depends on, add-ons), as Studio searches the module's resolve scope;
 * the finding names the first other class with the code, the module's own first.
 */
class DesignTimeReportsRule : Rule {

    override val info = RuleInfo(
        id = "JmixDesignTimeReports",
        name = "Invalid report definition",
        description = "Checks @ReportDef classes: a report code that no other report of the module, the modules it " +
            "depends on or its add-ons has, one root @BandDef declared first, band names " +
            "and parents, streaming bands, at least one @TemplateDef with unique codes and one default, unique " +
            "input parameter aliases, and public, non-abstract delegate methods without parameters.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val reports = context.classes.projectClasses.filter { it.hasAnnotation(Reports.REPORT_DEF) }
        if (reports.isEmpty()) return emptyList()
        val scopeReports by lazy { context.scopeClasses(Reports.REPORT_DEF).map { it.info } }
        return reports.flatMap { ReportChecks(context, it) { scopeReports }.findings() }
    }

    private inner class ReportChecks(
        private val context: LintContext,
        private val report: ClassInfo,
        private val scopeReports: () -> List<ClassInfo>,
    ) {
        private val findings = mutableListOf<Finding>()
        private val bands = repeated(Reports.BAND_DEF, Reports.BAND_DEFS).mapIndexed { index, annotation -> Band(index, annotation) }
        private val templates = repeated(Reports.TEMPLATE_DEF, Reports.TEMPLATE_DEFS)
        private val inputParameters = repeated(Reports.INPUT_PARAMETER_DEF, Reports.INPUT_PARAMETER_DEFS)

        fun findings(): List<Finding> {
            checkReportDef()
            checkBands()
            checkStreamingBands()
            checkTemplates()
            checkInputParameters()
            checkDelegateMethods()
            return findings
        }

        private fun checkReportDef() {
            val annotation = report.annotation(Reports.REPORT_DEF) ?: return
            val code = annotation.string(CODE)
            if (code.isNullOrEmpty()) {
                val location = if (annotation.isDeclared(CODE)) context.locateAnnotation(report, Reports.REPORT_DEF, 0, CODE) else context.locate(report)
                report("Report code is mandatory; specify a non-empty code attribute on @ReportDef", location, "code")
                return
            }
            val duplicate = scopeReports().firstOrNull { it.name != report.name && it.annotation(Reports.REPORT_DEF)?.string(CODE) == code }
                ?: return
            report("Code $code is already used by ${duplicate.displayName}", context.locate(report), "code:duplicate")
        }

        private fun checkBands() {
            val rootIndex = bands.indexOfFirst { it.isRoot }
            if (rootIndex < 0) {
                report("Report definition class must declare a root @BandDef annotation (with root = true)", context.locate(report), "root")
            } else if (rootIndex > 0) {
                report("Root @BandDef must be declared before other @BandDef annotations", context.locate(report), "rootOrder")
            }
            val seenNames = mutableSetOf<String>()
            var rootSeen = false
            for (band in bands) {
                if (band.name != null && !seenNames.add(band.name)) {
                    report("Duplicate band name ${band.name} within report definition", band.location(), "band:${band.index}:name")
                }
                when {
                    band.isRoot -> {
                        if (rootSeen) report("More than one root @BandDef declared in the report", band.location(), "band:${band.index}:root")
                        rootSeen = true
                        if (band.parent != null) {
                            report("Root @BandDef cannot have a parent attribute", band.location(PARENT, STREAMING), "band:${band.index}:parent")
                        }
                    }
                    band.parent == null -> report(
                        "Non-root @BandDef ${band.name.orEmpty()} must have a parent attribute", band.location(), "band:${band.index}:parent",
                    )
                    band.parent !in seenNames -> report(
                        "Parent band ${band.parent} referenced from @BandDef ${band.name.orEmpty()} is not defined, or defined below its child",
                        band.location(PARENT, STREAMING), "band:${band.index}:parent",
                    )
                }
            }
        }

        private fun checkStreamingBands() {
            val streamingBands = bands.filter { it.isStreaming }
            if (streamingBands.isEmpty()) return
            val rootName = bands.firstOrNull { it.isRoot }?.name
            val parentNames = bands.mapNotNull { it.parent }.toSet()
            for (band in streamingBands) {
                val name = band.name.orEmpty()
                if (rootName != null && band.parent != rootName) {
                    report(
                        "Streaming band $name must be a first-level band, a direct child of the root band",
                        band.location(PARENT, STREAMING), "band:${band.index}:level",
                    )
                }
                if (!band.isHorizontal) {
                    report("Streaming band $name must be horizontal", band.location(ORIENTATION, STREAMING), "band:${band.index}:orientation")
                }
                if (band.name != null && band.name in parentNames) {
                    report("Streaming band $name must not have child bands", band.location(STREAMING), "band:${band.index}:children")
                }
                val dataSetType = band.dataSetTypes.singleOrNull()
                if (band.dataSetTypes.size != 1) {
                    report("Streaming band $name must have exactly one @DataSetDef", band.location(DATA_SETS, STREAMING), "band:${band.index}:dataSets")
                } else if (dataSetType !in STREAMING_DATA_SET_TYPES) {
                    report(
                        "Data set of the streaming band $name must be of the SQL or JPQL type",
                        band.location(DATA_SETS, STREAMING), "band:${band.index}:dataSets",
                    )
                }
                if (streamingBands.size > 1) {
                    report("A report can have only one @BandDef with streaming = true", band.location(STREAMING), "band:${band.index}:streaming")
                }
            }
            for (band in bands) {
                if (band.isHorizontal || band.isStreaming) continue
                report(
                    "Band ${band.name.orEmpty()} must be horizontal: a report with a streaming band cannot contain vertical or cross bands",
                    band.location(ORIENTATION, STREAMING), "band:${band.index}:orientation",
                )
            }
        }

        private fun checkTemplates() {
            if (templates.isEmpty()) {
                report("Report definition class must declare at least one @TemplateDef annotation", context.locate(report), "template")
            }
            val seenCodes = mutableSetOf<String>()
            var defaultSeen = false
            templates.forEachIndexed { index, template ->
                val code = template.string(CODE)
                if (!code.isNullOrEmpty() && !seenCodes.add(code)) {
                    report(
                        "Duplicate template code $code within report definition",
                        context.locateAnnotation(report, Reports.TEMPLATE_DEF, index, CODE), "template:$index:code",
                    )
                }
                if (template.boolean(IS_DEFAULT) == true) {
                    if (defaultSeen) {
                        report(
                            "More than one @TemplateDef with isDefault = true",
                            context.locateAnnotation(report, Reports.TEMPLATE_DEF, index, IS_DEFAULT), "template:$index:default",
                        )
                    }
                    defaultSeen = true
                }
            }
        }

        private fun checkInputParameters() {
            val seenAliases = mutableSetOf<String>()
            inputParameters.forEachIndexed { index, parameter ->
                val alias = parameter.string(ALIAS)?.takeIf { it.isNotEmpty() } ?: return@forEachIndexed
                if (!seenAliases.add(alias)) {
                    report(
                        "Duplicate input parameter alias $alias within report definition",
                        context.locateAnnotation(report, Reports.INPUT_PARAMETER_DEF, index, ALIAS), "parameter:$index:alias",
                    )
                }
            }
        }

        private fun checkDelegateMethods() {
            for (method in report.methods.filter { it.hasAnnotation(*Reports.DELEGATES) }) {
                val location = context.locate(method)
                val target = "${method.name}${method.descriptor}"
                if (method.isAbstract) report("Delegate method must be non-abstract", location, "$target:abstract")
                if (!method.isPublic) report("Delegate method must be public", location, "$target:public")
                if (method.parameterTypeNames.isNotEmpty()) report("Delegate method must declare zero arguments", location, "$target:parameters")
            }
        }

        private fun report(message: String, location: Location?, check: String) {
            findings += finding(message, location, "${report.displayName}@$check")
        }

        /** The annotations of [typeName] in declaration order, written once or repeated. */
        private fun repeated(typeName: String, containerName: String): List<AnnotationInfo> =
            listOfNotNull(report.annotation(typeName)) + report.annotation(containerName)?.annotations("value").orEmpty()

        private inner class Band(val index: Int, annotation: AnnotationInfo) {
            val name: String? = annotation.string(NAME)?.takeIf { it.isNotEmpty() }
            val parent: String? = annotation.string(PARENT)?.takeIf { it.isNotEmpty() }
            val isRoot: Boolean = annotation.boolean(ROOT) == true
            val isStreaming: Boolean = annotation.boolean(STREAMING) == true

            /** The default orientation unless another one is declared. */
            val isHorizontal: Boolean = annotation.enumConstant(ORIENTATION)?.let { it == HORIZONTAL } ?: true
            val dataSetTypes: List<String?> = annotation.annotations(DATA_SETS).map { it.enumConstant(TYPE) }

            /** The `@BandDef`, or the value of the first of [arguments] written in it. */
            fun location(vararg arguments: String): Location? = context.locateAnnotation(report, Reports.BAND_DEF, index, *arguments)
        }
    }

    private companion object {
        const val CODE = "code"
        const val NAME = "name"
        const val PARENT = "parent"
        const val ROOT = "root"
        const val STREAMING = "streaming"
        const val ORIENTATION = "orientation"
        const val DATA_SETS = "dataSets"
        const val TYPE = "type"
        const val IS_DEFAULT = "isDefault"
        const val ALIAS = "alias"
        const val HORIZONTAL = "HORIZONTAL"

        /** Data set types whose loaders can stream from a database cursor. */
        val STREAMING_DATA_SET_TYPES = setOf("SQL", "JPQL")
    }
}
