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

package io.jmix.lint.fixtures.views;

import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.Route;
import io.jmix.flowui.fragment.Fragment;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.theme.ThemeUtilityClasses;
import io.jmix.flowui.view.View;
import io.jmix.flowui.view.ViewController;
import org.springframework.transaction.annotation.Transactional;

@Route("orders")
@ViewController("Order.list")
@Transactional
class OrderListView extends View<Span> { // expect: TransactionalAnnotationUsageInspection, expect: JmixFlowViewController

    @Transactional
    public void save() { // expect: TransactionalAnnotationUsageInspection
    }

    Object build() {
        JmixButton button = new JmixButton(); // expect: JmixIncorrectCreateGuiComponent
        return new Span();
    }
}

@Route("orders")
@ViewController("Order.copy")
class OrderCopyView extends View<Span> { // expect: JmixFlowViewController
}

@Route("customers")
@ViewController("Customer.list")
class CustomerListView extends View<Span> { // expect: JmixFlowViewController
}

// Replaces the view, as an application replaces a view of an add-on: the same id and route
@Route("customers")
@ViewController("Customer.list")
class CustomerListViewReplacement extends CustomerListView { // expect: JmixFlowViewController
}

@Route("no-controller-annotation")
class NotAController extends View<Span> {
    @Transactional
    public void save() {
    }
}

class PlainService {
    @Transactional
    public void save() {
    }

    Object build() {
        return new JmixButton(); // expect: JmixIncorrectCreateGuiComponent
    }
}

class OrderFragment extends Fragment<Span> {
    @Transactional
    void load() { // expect: TransactionalAnnotationUsageInspection
    }
}

@ThemeUtilityClasses
class AppStyles {
    public static final String PRIMARY = "primary";
    public static String secondary = "secondary"; // expect: JmixFlowThemeUtilityClasses
    public final String tertiary = "tertiary"; // expect: JmixFlowThemeUtilityClasses
    public static final int SIZE = 1;
}

class NotStyles {
    public static String secondary = "secondary";
}
