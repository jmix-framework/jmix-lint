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

package io.jmix.lint.fixtures.reports;

import io.jmix.reports.annotation.BandDef;
import io.jmix.reports.annotation.DataSetDef;
import io.jmix.reports.annotation.InputParameterDef;
import io.jmix.reports.annotation.InputParameterDelegate;
import io.jmix.reports.annotation.ReportDef;
import io.jmix.reports.annotation.ReportDelegate;
import io.jmix.reports.annotation.TemplateDef;
import io.jmix.reports.annotation.TemplateDelegate;
import io.jmix.reports.entity.DataSetType;
import io.jmix.reports.entity.Orientation;

@ReportDef(code = "valid", name = "Valid")
@TemplateDef(code = "default", filePath = "valid.xlsx", isDefault = true)
@BandDef(name = "Root", root = true)
@BandDef(name = "Orders", parent = "Root", streaming = true, dataSets = @DataSetDef(name = "orders", type = DataSetType.JPQL))
@InputParameterDef(alias = "from")
class ValidReport {
    @ReportDelegate
    public Object delegate() {
        return null;
    }
}

@ReportDef(name = "No code")
@TemplateDef(code = "default", filePath = "a.xlsx")
@BandDef(name = "Root", root = true)
class MissingCodeReport { // expect: JmixDesignTimeReports
}

@ReportDef(code = "", name = "Empty code") // expect: JmixDesignTimeReports
@TemplateDef(code = "default", filePath = "a.xlsx")
@BandDef(name = "Root", root = true)
class EmptyCodeReport {
}

@ReportDef(code = "structure")
@BandDef(name = "Section", parent = "Root") // expect: JmixDesignTimeReports
class MissingRootAndTemplateReport { // expect: JmixDesignTimeReports expect: JmixDesignTimeReports
}

@ReportDef(code = "bands")
@TemplateDef(code = "default", filePath = "a.xlsx")
@BandDef(name = "Header", parent = "Root") // expect: JmixDesignTimeReports
@BandDef(name = "Root", root = true, parent = "Other") // expect: JmixDesignTimeReports
@BandDef(name = "Second", root = true) // expect: JmixDesignTimeReports
@BandDef(name = "Header", parent = "Root") // expect: JmixDesignTimeReports
@BandDef(name = "Orphan") // expect: JmixDesignTimeReports
class BandsReport { // expect: JmixDesignTimeReports
}

@ReportDef(code = "streaming")
@TemplateDef(code = "default", filePath = "a.xlsx")
@BandDef(name = "Root", root = true)
@BandDef(name = "Level1", parent = "Root")
@BandDef(name = "Deep", parent = "Level1", streaming = true, // expect: JmixDesignTimeReports expect: JmixDesignTimeReports
        orientation = Orientation.VERTICAL, // expect: JmixDesignTimeReports
        dataSets = {@DataSetDef(name = "a", type = DataSetType.SQL), @DataSetDef(name = "b", type = DataSetType.SQL)}) // expect: JmixDesignTimeReports
@BandDef(name = "Groovy", parent = "Root", streaming = true, // expect: JmixDesignTimeReports
        dataSets = @DataSetDef(name = "g", type = DataSetType.GROOVY)) // expect: JmixDesignTimeReports
@BandDef(name = "Cross", parent = "Root", orientation = Orientation.CROSS) // expect: JmixDesignTimeReports
class StreamingReport {
}

@ReportDef(code = "templates")
@TemplateDef(code = "default", filePath = "a.xlsx", isDefault = true)
@TemplateDef(code = "default", filePath = "b.xlsx", isDefault = true) // expect: JmixDesignTimeReports expect: JmixDesignTimeReports
@BandDef(name = "Root", root = true)
@InputParameterDef(alias = "param")
@InputParameterDef(alias = "param") // expect: JmixDesignTimeReports
abstract class TemplatesReport {
    @ReportDelegate
    public abstract Object abstractDelegate(); // expect: JmixDesignTimeReports

    @InputParameterDelegate(alias = "param")
    private Object privateDelegate() { // expect: JmixDesignTimeReports
        return null;
    }

    @TemplateDelegate(code = "default")
    public Object delegateWithArguments(String argument) { // expect: JmixDesignTimeReports
        return null;
    }
}
