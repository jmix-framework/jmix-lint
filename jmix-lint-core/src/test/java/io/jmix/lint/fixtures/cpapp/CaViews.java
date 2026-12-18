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

package io.jmix.lint.fixtures.cpapp;

import com.vaadin.flow.router.Route;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.ViewController;
import io.jmix.reports.annotation.BandDef;
import io.jmix.reports.annotation.ReportDef;
import io.jmix.reports.annotation.TemplateDef;

// The route of an add-on view
@Route("cp-orders")
@ViewController("ca_Order.list")
class CaOrderListView extends StandardView { // expect: JmixFlowViewController
}

@Route("ca-customers")
@ViewController
class CaInferredView extends StandardView {
}

// The code of an add-on report
@ReportDef(code = "cpl-sales", name = "Sales")
@TemplateDef(code = "default", filePath = "sales.xlsx", isDefault = true)
@BandDef(name = "Root", root = true)
class CaSalesReport { // expect: JmixDesignTimeReports
}

@ReportDef(code = "ca-orders", name = "Orders")
@TemplateDef(code = "default", filePath = "orders.xlsx", isDefault = true)
@BandDef(name = "Root", root = true)
class CaOrdersReport {
}
