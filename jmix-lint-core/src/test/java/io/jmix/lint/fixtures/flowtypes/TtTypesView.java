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

package io.jmix.lint.fixtures.flowtypes;

import com.example.actions.AppCloseAction;
import com.example.actions.AppCreateAction;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.tabs.Tab;
import io.jmix.flowui.action.list.CreateAction;
import io.jmix.flowui.component.grid.DataGridColumn;
import io.jmix.flowui.action.view.ViewCloseAction;
import io.jmix.flowui.component.textfield.TypedTextField;
import io.jmix.flowui.facet.UrlQueryParametersFacet;
import io.jmix.flowui.kit.action.Action;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.CollectionLoader;
import io.jmix.flowui.model.InstanceContainer;
import io.jmix.flowui.model.InstanceLoader;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

@ViewController("tt_TypesView")
@ViewDescriptor("tt-types-view.xml")
public class TtTypesView extends StandardView {

    @ViewComponent
    private TypedTextField<String> saveBtn; // expect: JmixScreenControllerInjects

    @ViewComponent
    private Component nameField;

    @ViewComponent
    private TypedTextField<String> chartBtn; // expect: JmixScreenControllerInjects

    // Loaders by the container around them
    @ViewComponent
    private CollectionLoader<TtOrder> ordersDl;

    @ViewComponent
    private CollectionLoader<TtOrder> orderDl; // expect: JmixScreenControllerInjects

    // The instance loader's target, InstanceContainer, doesn't take a collection container
    @ViewComponent("ordersDl")
    private InstanceLoader<TtOrder> ordersInstanceLoader; // expect: JmixScreenControllerInjects

    @ViewComponent
    private InstanceContainer<TtOrder> ordersDc;

    @ViewComponent
    private CollectionContainer<TtOrder> orderDc; // expect: JmixScreenControllerInjects

    @ViewComponent
    private UrlQueryParametersFacet queryParameters;

    // A custom action can be of any subclass of BaseAction
    @ViewComponent
    private CreateAction<TtOrder> customAction;

    @ViewComponent
    private CreateAction<TtOrder> closeAction; // expect: JmixScreenControllerInjects

    // The application's action replaces Jmix's, and doesn't extend it
    @ViewComponent("closeAction")
    private ViewCloseAction standardCloseAction; // expect: JmixScreenControllerInjects

    @ViewComponent("closeAction")
    private AppCloseAction appCloseAction;

    // Two actions of the application have the type
    @ViewComponent
    private CreateAction<TtOrder> helpAction;

    // An action of the application (@ActionType)
    @ViewComponent
    private CreateAction<TtOrder> exportAction; // expect: JmixScreenControllerInjects

    // An action of the application whose abstract base has its type: the base isn't one Jmix creates
    @ViewComponent
    private CreateAction<TtOrder> reportAction; // expect: JmixScreenControllerInjects

    // The add-on with the action's class isn't on the classpath
    @ViewComponent
    private JmixButton bulkAction;

    @ViewComponent("ordersGrid.create")
    private JmixButton gridCreate; // expect: JmixScreenControllerInjects

    @ViewComponent("ordersGrid.create")
    private Action gridCreateAction;

    // A column of the grid by its property
    @ViewComponent("ordersGrid.number")
    private DataGridColumn<TtOrder> numberColumn;

    @ViewComponent("ordersGrid.number")
    private JmixButton numberColumnButton; // expect: JmixScreenControllerInjects

    // The application's action replaces Jmix's and extends it
    @ViewComponent("ordersGrid.create")
    private AppCreateAction<TtOrder> gridAppCreate;

    @ViewComponent("ordersGrid.create")
    private CreateAction<TtOrder> gridStandardCreate;

    @ViewComponent
    private Tab mainTab;

    @ViewComponent
    private JmixButton tabBtn;

    // Of the wrong type, not reported for the lazy tab too
    @ViewComponent
    private JmixButton lazyField; // expect: JmixScreenControllerInjects

    @ViewComponent
    private FormLayout.FormItem nameItem;

    @ViewComponent("nameItem")
    private JmixButton nameItemButton; // expect: JmixScreenControllerInjects

    @ViewComponent
    private JmixButton itemField; // expect: JmixScreenControllerInjects

    // The class the fragment and the generic component name
    @ViewComponent
    private TtAddressFragment addressFragment;

    @ViewComponent("addressFragment")
    private TtComponentFragment otherFragment; // expect: JmixScreenControllerInjects

    @ViewComponent
    private Span genericSpan;

    // Two elements of the kits have the name
    @ViewComponent
    private TypedTextField<String> ambiguousItem;

    @ViewComponent
    private JmixButton unknown;
}
