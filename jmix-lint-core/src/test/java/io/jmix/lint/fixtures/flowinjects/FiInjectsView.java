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

package io.jmix.lint.fixtures.flowinjects;

import com.vaadin.flow.component.Component;
import io.jmix.flowui.component.grid.DataGridColumn;
import io.jmix.flowui.facet.Facet;
import io.jmix.flowui.kit.action.Action;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.CollectionLoader;
import io.jmix.flowui.model.DataContext;
import io.jmix.flowui.view.Install;
import io.jmix.flowui.view.MessageBundle;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Target;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.function.Function;

@ViewController("fi_InjectsView")
@ViewDescriptor("fi-injects-view.xml")
public class FiInjectsView extends StandardView {

    // Components, actions, data containers and loaders by the field name or the annotation's value
    @ViewComponent
    private JmixButton saveBtn;

    @ViewComponent
    private JmixButton missingBtn; // expect: JmixScreenControllerInjects

    @ViewComponent("saveBtn")
    private JmixButton renamedBtn;

    @ViewComponent("missingBtn")
    private JmixButton otherBtn; // expect: JmixScreenControllerInjects

    @ViewComponent
    private CollectionContainer<FiCustomer> customersDc;

    @ViewComponent
    private CollectionLoader<FiCustomer> missingDl; // expect: JmixScreenControllerInjects

    @ViewComponent
    private Action refreshAction;

    @ViewComponent("customersDataGrid.create")
    private Action createAction;

    @ViewComponent
    private Action missingAction; // expect: JmixScreenControllerInjects

    // Parts of a grid by a path: a column it has, and parts it doesn't have, which Jmix leaves null
    @ViewComponent("customersDataGrid.name")
    private DataGridColumn<FiCustomer> nameColumn;

    @ViewComponent("customersDataGrid.missingColumn")
    private DataGridColumn<FiCustomer> missingColumn; // expect: JmixScreenControllerInjects

    @ViewComponent("customersDataGrid.missingAction")
    private Action gridMissingAction; // expect: JmixScreenControllerInjects

    // Parts Jmix finds otherwise: a component of a grid's empty-state component, the column includeAll adds for a
    // property of the entity and a component of a layout
    @ViewComponent("customersDataGrid.emptyLabel")
    private Component emptyLabel;

    @ViewComponent("allCustomersGrid.name")
    private DataGridColumn<FiCustomer> allNameColumn;

    @ViewComponent("box.boxButton")
    private JmixButton boxButton;

    // Facets, the data context and other types aren't looked up
    @ViewComponent
    private Facet missingFacet;

    @ViewComponent
    private DataContext dataContext;

    @ViewComponent
    private String missingText;

    // Jmix loads the first tab of a tab sheet whatever its lazy attribute says
    @ViewComponent
    private JmixButton firstTabBtn;

    @ViewComponent
    private JmixButton lazyBtn; // expect: JmixScreenControllerInjects

    // In a tab sheet without an id
    @ViewComponent
    private JmixButton plainLazyBtn; // expect: JmixScreenControllerInjects

    @Autowired
    private JmixButton autowiredBtn; // expect: JmixScreenControllerInjects

    @Autowired(required = false)
    private JmixButton optionalBtn;

    @Autowired
    private JmixButton lazyAutowiredBtn; // expect: JmixScreenControllerInjects

    // A Spring bean, which Jmix doesn't put the element with its name into
    @Autowired
    private FiNotifications notifications;

    private JmixButton plainBtn;

    // Jmix 2.3 and later inject a MessageBundle with @ViewComponent
    @ViewComponent
    private MessageBundle messageBundle;

    @Autowired
    private MessageBundle autowiredMessages; // expect: JmixScreenControllerInjects

    @Autowired
    @ViewComponent
    private MessageBundle bothMessages;

    // Install targets: components, parts of components, data containers and the controller itself
    @Install(to = "customersDataGrid", subject = "tooltipGenerator")
    protected String customersDataGridTooltipGenerator(FiCustomer customer) {
        return "";
    }

    // A missing target has no installation point either, as Studio reports
    @Install(to = "missingGrid", subject = "tooltipGenerator")
    protected String missingGridTooltipGenerator(FiCustomer customer) { // expect: JmixInvalidInstalledDelegate, expect: JmixInvalidInstalledDelegate
        return "";
    }

    @Install(to = "missingGrid", subject = "tooltipGenerator", required = false)
    protected String optionalGridTooltipGenerator(FiCustomer customer) {
        return "";
    }

    @Install(to = "customersDataGrid.create", subject = "afterSaveHandler")
    protected void customersDataGridCreateAfterSaveHandler(FiCustomer customer) {
    }

    // A listener isn't installed
    @Install(to = "customersDc", target = Target.DATA_CONTAINER, subject = "itemPropertyChange")
    protected void customersDcItemPropertyChange(Object event) { // expect: JmixInvalidInstalledDelegate
    }

    @Install(to = "missingDc", target = Target.DATA_CONTAINER, subject = "itemPropertyChange")
    protected void missingDcItemPropertyChange(Object event) { // expect: JmixInvalidInstalledDelegate, expect: JmixInvalidInstalledDelegate
    }

    @Install(target = Target.DATA_CONTEXT, subject = "saveDelegate")
    protected Object saveDelegate(Object saveContext) {
        return null;
    }

    // A blank target is the view, which has the installation point
    @Install(subject = "titleGenerator")
    protected String titleGenerator(Function<String, String> next) {
        return "";
    }

    public void setTitleGenerator(Function<Function<String, String>, String> titleGenerator) {
    }
}
