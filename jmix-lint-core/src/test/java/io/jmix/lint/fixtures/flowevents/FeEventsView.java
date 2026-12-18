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

package io.jmix.lint.fixtures.flowevents;

import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.ComponentEvent;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.data.selection.SelectionEvent;
import io.jmix.flowui.component.textfield.TypedTextField;
import io.jmix.flowui.kit.action.ActionPerformedEvent;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.CollectionLoader;
import io.jmix.flowui.model.InstanceContainer;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.Target;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

// The cases of Studio's InvalidEventHandlerFlowUiInspectionTest (testJava) and more
@ViewController("fe_EventsView")
@ViewDescriptor("fe-events-view.xml")
public class FeEventsView extends StandardView {

    @Subscribe("updateStockButton")
    public void onUpdateStockButtonClickWrong(final ActionPerformedEvent event) { // expect: JmixInvalidEventHandler
    }

    @Subscribe("anotherButton")
    public void onAnotherButtonClickValid(final ClickEvent<JmixButton> event) {
    }

    // A superclass of the event fits too
    @Subscribe("anotherButton")
    public void onAnotherButtonComponentEvent(final ComponentEvent<?> event) {
    }

    @Subscribe("theFragment")
    public void onFragmentEventValid(final FeFragment.MyEvent event) {
    }

    @Subscribe("theFragment")
    public void onFragmentEventWrong(final ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }

    // The class of the fragment isn't on the classpath
    @Subscribe("missingClassFragment")
    public void onMissingClassFragmentClick(final ClickEvent<JmixButton> event) {
    }

    // The event type comes from the type arguments of the field's supertypes
    @Subscribe("nameField")
    public void onNameFieldValueChange(final AbstractField.ComponentValueChangeEvent<TypedTextField<String>, String> event) {
    }

    @Subscribe("nameField")
    public void onNameFieldClick(final ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }

    // Two listeners have the type: the subject tells them apart
    @Subscribe(id = "details", subject = "toggleListener")
    public void onDetailsToggle(final Details.OpenedChangeEvent event) {
    }

    @Subscribe(id = "details", subject = "toggleListener")
    public void onDetailsToggleWrong(final SelectionEvent event) { // expect: JmixInvalidEventHandler
    }

    @Subscribe(id = "details", subject = "unknownListener")
    public void onDetailsUnknown(final SelectionEvent event) {
    }

    @Subscribe(id = "details")
    public void onDetailsAny(final SelectionEvent event) { // expect: JmixInvalidEventHandler
    }

    // Data components by their kits
    @Subscribe(id = "ordersDc", target = Target.DATA_CONTAINER)
    public void onOrdersDcItemChange(final InstanceContainer.ItemChangeEvent<FeOrder> event) {
    }

    @Subscribe(id = "ordersDc", target = Target.DATA_CONTAINER)
    public void onOrdersDcCollectionChange(final CollectionContainer.CollectionChangeEvent<FeOrder> event) {
    }

    @Subscribe(id = "ordersDc", target = Target.DATA_CONTAINER)
    public void onOrdersDcClick(final ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }

    @Subscribe(id = "ordersDl", target = Target.DATA_LOADER)
    public void onOrdersDlPreLoad(final CollectionLoader.PreLoadEvent<FeOrder> event) {
    }

    // The action of a component
    @Subscribe("ordersGrid.create")
    public void onOrdersGridCreate(final ActionPerformedEvent event) {
    }

    @Subscribe("ordersGrid.create")
    public void onOrdersGridCreateClick(final ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }

    // A part the grid doesn't have; an element of its context menu, which isn't checked
    @Subscribe("ordersGrid.missingAction")
    public void onOrdersGridMissingAction(final ActionPerformedEvent event) { // expect: JmixInvalidEventHandler
    }

    @Subscribe(id = "ordersGrid.missingAction", required = false)
    public void onOrdersGridMissingActionNotRequired(final ActionPerformedEvent event) {
    }

    @Subscribe("ordersGrid.ordersMenuItem")
    public void onOrdersGridOrdersMenuItem(final ActionPerformedEvent event) {
    }
}
