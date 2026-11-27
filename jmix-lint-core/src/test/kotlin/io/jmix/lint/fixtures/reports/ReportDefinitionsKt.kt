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
