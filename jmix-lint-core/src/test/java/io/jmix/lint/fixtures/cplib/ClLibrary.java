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
