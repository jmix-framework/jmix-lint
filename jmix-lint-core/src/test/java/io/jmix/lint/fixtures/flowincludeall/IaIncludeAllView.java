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

package io.jmix.lint.fixtures.flowincludeall;

import com.vaadin.flow.component.Component;
import io.jmix.flowui.kit.action.ActionPerformedEvent;
import io.jmix.flowui.view.Install;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

/**
 * Columns of grids whose `columns` have `includeAll`: Jmix adds one for each property of the grid's entity (of its
 * container's class, of the entity a nested container's property refers to, of its `metaClass`) that `exclude`
 * doesn't name, and leaves out a declared column without a property.
 */
@ViewController("ia_IncludeAllView")
@ViewDescriptor("ia-include-all-view.xml")
public class IaIncludeAllView extends StandardView {

    // Columns Jmix adds, and a declared column with a property
    @ViewComponent("itemsGrid.name")
    private Component itemsName;

    @ViewComponent("groupItemsGrid.price")
    private Component groupItemsPrice;

    @ViewComponent("metaGrid.name")
    private Component metaName;

    @ViewComponent("itemsGrid.cost")
    private Component itemsCost;

    // Columns it doesn't add: not a property of the entity, a property that exclude names, a path that isn't declared,
    // and a declared column without a property, which includeAll leaves out
    @ViewComponent("itemsGrid.missing")
    private Component itemsMissing; // expect: JmixScreenControllerInjects

    @ViewComponent("itemsGrid.secret")
    private Component itemsSecret; // expect: JmixScreenControllerInjects

    @ViewComponent("itemsGrid.[name.length]")
    private Component itemsPath; // expect: JmixScreenControllerInjects

    @ViewComponent("itemsGrid.custom")
    private Component itemsCustom; // expect: JmixScreenControllerInjects

    @ViewComponent("groupItemsGrid.title")
    private Component groupItemsTitle; // expect: JmixScreenControllerInjects

    @ViewComponent("metaGrid.missing")
    private Component metaMissing; // expect: JmixScreenControllerInjects

    @Subscribe("itemsGrid.name")
    public void onItemsGridName(final ActionPerformedEvent event) {
    }

    @Subscribe("itemsGrid.missing")
    public void onItemsGridMissing(final ActionPerformedEvent event) { // expect: JmixInvalidEventHandler
    }

    @Subscribe("itemsGrid.custom")
    public void onItemsGridCustom(final ActionPerformedEvent event) { // expect: JmixInvalidEventHandler
    }

    @Install(to = "itemsGrid.name", subject = "tooltipGenerator")
    protected String itemsGridNameTooltipGenerator(IaItem item) {
        return "";
    }

    // A part the grid doesn't have has no installation point either
    @Install(to = "itemsGrid.missing", subject = "tooltipGenerator")
    protected String itemsGridMissingTooltipGenerator(IaItem item) { // expect: JmixInvalidInstalledDelegate expect: JmixInvalidInstalledDelegate
        return "";
    }

    @Install(to = "itemsGrid.custom", subject = "tooltipGenerator")
    protected String itemsGridCustomTooltipGenerator(IaItem item) { // expect: JmixInvalidInstalledDelegate expect: JmixInvalidInstalledDelegate
        return "";
    }
}
