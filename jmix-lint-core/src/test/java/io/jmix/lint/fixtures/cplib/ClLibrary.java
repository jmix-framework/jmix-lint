package io.jmix.lint.fixtures.cplib;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import io.jmix.core.metamodel.annotation.DatatypeDef;
import io.jmix.flowui.fragment.Fragment;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.ViewController;
import io.jmix.reports.annotation.BandDef;
import io.jmix.reports.annotation.ReportDef;
import io.jmix.reports.annotation.TemplateDef;
import io.jmix.security.role.annotation.ResourceRole;

import java.math.BigDecimal;

// Classes of an add-on: the tests put them in a jar on the classpath of the cpapp module.

@DatatypeDef(id = "cpl_money", javaClass = BigDecimal.class)
class ClMoneyDatatype {
}

@ResourceRole(name = "Library auditor", code = "cpl-auditor")
interface ClAuditorRole {
}

@Route("cp-orders")
@ViewController("cpl_Product.list")
class ClProductListView extends StandardView {
}

class ClAddressFragment extends Fragment<Component> {
}

@ReportDef(code = "cpl-sales", name = "Sales")
@TemplateDef(code = "default", filePath = "sales.xlsx", isDefault = true)
@BandDef(name = "Root", root = true)
class ClSalesReport {
}
