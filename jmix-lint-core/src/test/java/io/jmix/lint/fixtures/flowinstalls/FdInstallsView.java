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

package io.jmix.lint.fixtures.flowinstalls;

import com.vaadin.flow.component.button.Button;
import io.jmix.core.LoadContext;
import io.jmix.core.SaveContext;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.Install;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Target;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

import java.util.List;
import java.util.Set;

// The cases of Studio's InvalidInstalledDelegateFlowUiInspectionTest (testJava, testDataContext) and more
@ViewController("fd_InstallsView")
@ViewDescriptor("fd-installs-view.xml")
public class FdInstallsView extends StandardView {

    @Install(to = "anotherButton", subject = "labelGenerator")
    public String wrongLabelGenerator(String wrong) { // expect: JmixInvalidInstalledDelegate
        return "Hi";
    }

    @Install(to = "anotherButton", subject = "labelGenerator")
    public String validLabelGenerator(Button button) {
        return "Hi";
    }

    // A subclass of the parameter fits too
    @Install(to = "anotherButton", subject = "labelGenerator")
    public String subclassLabelGenerator(JmixButton button) {
        return "Hi";
    }

    @Install(to = "anotherButton", subject = "unknownGenerator")
    public String unknownGenerator(Button button) { // expect: JmixInvalidInstalledDelegate
        return "Hi";
    }

    // The type variable of the grid's class
    @Install(to = "ordersGrid", subject = "tooltipGenerator")
    public String ordersGridTooltipGenerator(FdOrder order) {
        return "";
    }

    @Install(to = "ordersGrid", subject = "tooltipGenerator")
    public String ordersGridTooltipGeneratorTwice(FdOrder order, String extra) { // expect: JmixInvalidInstalledDelegate
        return "";
    }

    // A setter that returns the component
    @Install(to = "details", subject = "summaryGenerator")
    public String detailsSummaryGenerator(Object details) { // expect: JmixInvalidInstalledDelegate
        return "";
    }

    // The loader's subject by @InstallSubject
    @Install(to = "ordersDl", target = Target.DATA_LOADER)
    protected List<FdOrder> ordersDlLoadDelegate(LoadContext<FdOrder> loadContext) {
        return List.of();
    }

    @Install(to = "ordersDl", target = Target.DATA_LOADER)
    protected List<FdOrder> ordersDlWrongLoadDelegate(String loadContext) { // expect: JmixInvalidInstalledDelegate
        return List.of();
    }

    // The data context, which has no id
    @Install(target = Target.DATA_CONTEXT)
    protected Set<Object> saveDelegate(SaveContext saveContext) {
        return Set.of();
    }

    @Install(target = Target.DATA_CONTEXT, subject = "saveDelegate")
    protected Set<Object> namedSaveDelegate(SaveContext saveContext) {
        return Set.of();
    }

    @Install(target = Target.DATA_CONTEXT, subject = "unknownDelegate")
    protected Set<Object> unknownDelegate(SaveContext saveContext) { // expect: JmixInvalidInstalledDelegate
        return Set.of();
    }

    // The action of a component
    @Install(to = "ordersGrid.create", subject = "afterSaveHandler")
    protected void ordersGridCreateAfterSaveHandler(FdOrder order) {
    }

    @Install(to = "ordersGrid.create", subject = "afterSaveHandler")
    protected void ordersGridCreateAfterSaveHandlerTwice(FdOrder order, FdOrder other) { // expect: JmixInvalidInstalledDelegate
    }

    // A column of the grid, by its property or its key, as Jmix's getSubPart finds it
    @Install(to = "ordersGrid.number", subject = "tooltipGenerator")
    protected String ordersGridNumberTooltipGenerator(FdOrder order) {
        return "";
    }

    @Install(to = "ordersGrid.number", subject = "tooltipGenerator")
    protected String ordersGridNumberTooltipGeneratorTwice(FdOrder order, String extra) { // expect: JmixInvalidInstalledDelegate
        return "";
    }

    @Install(to = "ordersGrid.number", subject = "unknownGenerator")
    protected String ordersGridNumberUnknownGenerator(FdOrder order) { // expect: JmixInvalidInstalledDelegate
        return "";
    }

    @Install(to = "ordersGrid.total", subject = "partNameGenerator")
    protected String ordersGridTotalPartNameGenerator(FdOrder order) {
        return "";
    }

    @Install(to = "ordersGrid.total", subject = "unknownGenerator")
    protected String ordersGridTotalUnknownGenerator(FdOrder order) { // expect: JmixInvalidInstalledDelegate
        return "";
    }

    @Install(to = "ordersGrid.[customer.name]", subject = "tooltipGenerator")
    protected String ordersGridCustomerNameTooltipGenerator(FdOrder order) {
        return "";
    }

    @Install(to = "ordersGrid.[customer.name]", subject = "unknownGenerator")
    protected String ordersGridCustomerNameUnknownGenerator(FdOrder order) { // expect: JmixInvalidInstalledDelegate
        return "";
    }

    // A part the grid doesn't have: the target is missing, as Jmix doesn't find it
    @Install(to = "ordersGrid.missingColumn", subject = "tooltipGenerator")
    protected String ordersGridMissingColumnTooltipGenerator(FdOrder order) { // expect: JmixInvalidInstalledDelegate, expect: JmixInvalidInstalledDelegate
        return "";
    }

    @Install(to = "ordersGrid.[customer.missing]", subject = "tooltipGenerator")
    protected String ordersGridCustomerMissingTooltipGenerator(FdOrder order) { // expect: JmixInvalidInstalledDelegate, expect: JmixInvalidInstalledDelegate
        return "";
    }

    @Install(to = "ordersGrid.missingColumn", subject = "tooltipGenerator", required = false)
    protected String ordersGridMissingColumnNotRequired(FdOrder order) {
        return "";
    }

    // Parts the grid finds other than columns and actions, columns of includeAll, a component in a layout and a
    // longer path: unchecked
    @Install(to = "ordersGrid.ordersMenuItem", subject = "tooltipGenerator")
    protected String ordersGridMenuItemTooltipGenerator(Object item) {
        return "";
    }

    @Install(to = "ordersGrid.emptyLabel", subject = "tooltipGenerator")
    protected String ordersGridEmptyLabelTooltipGenerator(Object label) {
        return "";
    }

    @Install(to = "allGrid.anyProperty", subject = "tooltipGenerator")
    protected String allGridAnyPropertyTooltipGenerator(FdOrder order) {
        return "";
    }

    @Install(to = "box.boxButton", subject = "tooltipGenerator")
    protected String boxButtonTooltipGenerator(Object button) {
        return "";
    }

    @Install(to = "ordersGrid.ordersMenu.ordersMenuItem", subject = "tooltipGenerator")
    protected String ordersGridMenuPathTooltipGenerator(Object item) {
        return "";
    }

    // A part of another component isn't known to be missing
    @Install(to = "details.unknownPart", subject = "tooltipGenerator")
    protected String detailsUnknownPartTooltipGenerator(Object part) {
        return "";
    }

    // A part that isn't looked up: the component is the target, unchecked
    @Install(to = "tabSheet.firstTab", subject = "tooltipGenerator")
    protected String firstTabTooltipGenerator(Object tab) {
        return "";
    }

    // The delegate of the class the fragment names
    @Install(to = "theFragment", subject = "changeHandler")
    protected void theFragmentChangeHandler(String value) {
    }

    @Install(to = "theFragment", subject = "changeHandler")
    protected void theFragmentChangeHandlerWrong(Integer value) { // expect: JmixInvalidInstalledDelegate
    }

    // The class the fragment names isn't on the classpath
    @Install(to = "missingClassFragment", subject = "changeHandler")
    protected void missingClassFragmentChangeHandler(String value) {
    }

    // A wildcard bounded by the field's type variable: the delegate is raw
    @Install(to = "nameField", subject = "validator")
    protected void nameFieldValidator(String value) {
    }

    @Install(to = "nameField", subject = "validator")
    protected void nameFieldValidatorTwice(String value, String other) { // expect: JmixInvalidInstalledDelegate
    }

    // A wildcard of a field that isn't generic: its bound, as for a lambda
    @Install(to = "passwordField", subject = "validator")
    protected void passwordFieldValidator(String value) {
    }

    @Install(to = "passwordField", subject = "validator")
    protected void passwordFieldValidatorObject(Object value) {
    }

    @Install(to = "passwordField", subject = "validator")
    protected void passwordFieldValidatorWrong(Integer value) { // expect: JmixInvalidInstalledDelegate
    }

    @Install(to = "passwordField", subject = "validator")
    protected void passwordFieldValidatorTwice(String value, String other) { // expect: JmixInvalidInstalledDelegate
    }

    // A path to a part of a component
    @Install(to = "ordersGrid.@editor", subject = "saveHandler")
    protected void ordersGridEditorSaveHandler(Object event) {
    }

    @Install(to = "ordersGrid.@missingPart", subject = "saveHandler")
    protected void ordersGridMissingPartSaveHandler(Object event) { // expect: JmixInvalidInstalledDelegate
    }
}
