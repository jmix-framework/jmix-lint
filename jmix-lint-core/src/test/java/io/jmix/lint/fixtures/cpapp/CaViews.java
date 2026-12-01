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
