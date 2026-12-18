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

package io.jmix.flowui.kit.meta.component;

import io.jmix.flowui.kit.meta.StudioAvailableChildrenInfo;
import io.jmix.flowui.kit.meta.StudioAvailableChildrenInfo.ClassInfo;
import io.jmix.flowui.kit.meta.StudioAvailableChildrenInfo.TagInfo;
import io.jmix.flowui.kit.meta.StudioComponent;
import io.jmix.flowui.kit.meta.StudioDataComponent;
import io.jmix.flowui.kit.meta.StudioFacet;
import io.jmix.flowui.kit.meta.StudioProperty;
import io.jmix.flowui.kit.meta.StudioPropertyGroups;
import io.jmix.flowui.kit.meta.StudioUiKit;

/** Stub of the components of jmix-flowui-kit; the generic component describes its class inline, as Jmix 2.x does. */
@StudioUiKit
public interface StudioComponents {

    // The root of a view and its layout, which Jmix 3.0.3's kit describes, the layout without a class
    @StudioComponent(classFqn = "io.jmix.flowui.view.View", xmlElement = "view")
    void view();

    @StudioComponent(xmlElement = "layout")
    void layout();

    @StudioComponent(classFqn = "io.jmix.flowui.kit.component.button.JmixButton", xmlElement = "button")
    void button();

    @StudioComponent(classFqn = "io.jmix.flowui.component.textfield.TypedTextField", xmlElement = "textField")
    void textField();

    @StudioComponent(classFqn = "io.jmix.flowui.component.textfield.JmixPasswordField", xmlElement = "passwordField")
    void passwordField();

    @StudioComponent(classFqn = "com.vaadin.flow.component.details.Details", xmlElement = "details")
    void details();

    @StudioComponent(classFqn = "io.jmix.flowui.component.grid.DataGrid", xmlElement = "dataGrid")
    void dataGrid();

    @StudioComponent(classFqn = "io.jmix.flowui.component.tabsheet.JmixTabSheet", xmlElement = "tabSheet")
    void tabSheet();

    @StudioComponent(classFqn = "com.vaadin.flow.component.orderedlayout.VerticalLayout", xmlElement = "vbox")
    void vbox();

    @StudioComponent(classFqn = "com.vaadin.flow.component.orderedlayout.HorizontalLayout", xmlElement = "hbox")
    void hbox();

    @StudioComponent(classFqn = "com.vaadin.flow.component.formlayout.FormLayout", xmlElement = "formLayout")
    void formLayout();

    @StudioComponent(classFqn = "io.jmix.flowui.fragment.Fragment", xmlElement = "fragment",
            propertyGroups = StudioPropertyGroups.FragmentComponent.class)
    void fragment();

    @StudioComponent(classFqn = "com.vaadin.flow.component.Component", xmlElement = "component",
            properties = @StudioProperty(xmlAttribute = "class", useAsInjectionType = true))
    void genericComponent();

    // Of an add-on's namespace
    @StudioComponent(classFqn = "io.jmix.flowui.kit.component.button.JmixButton", xmlElement = "chartButton",
            xmlns = "http://jmix.io/schema/charts/ui", xmlnsAlias = "c",
            availableChildren = @StudioAvailableChildrenInfo(totalChildrenCount = 0))
    void chartButton();

    // A component with the name of an element of a section
    @StudioComponent(classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "footer",
            availableChildren = @StudioAvailableChildrenInfo(totalChildrenCount = 0))
    void footer();

    // The children components allow, as in Jmix 3.0.3's kit
    @StudioComponent(classFqn = "com.vaadin.flow.component.orderedlayout.VerticalLayout", xmlElement = "sidePanelLayout",
            availableChildren = @StudioAvailableChildrenInfo(totalChildrenCount = 2))
    void sidePanelLayout();

    @StudioComponent(classFqn = "com.vaadin.flow.component.orderedlayout.VerticalLayout", xmlElement = "scroller",
            availableChildren = @StudioAvailableChildrenInfo(
                    availableClasses = @ClassInfo(qualifiedName = "com.vaadin.flow.component.Component", maxCount = 1)))
    void scroller();

    @StudioComponent(classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "html",
            availableChildren = @StudioAvailableChildrenInfo(availableTags = {
                    @TagInfo(qualifiedName = "content", maxCount = 1),
                    @TagInfo(qualifiedName = "footer", maxCount = 1)
            }))
    void html();

    @StudioComponent(classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "h1",
            availableChildren = @StudioAvailableChildrenInfo(
                    availableTags = @TagInfo(qualifiedName = StudioAvailableChildrenInfo.ANY_TAG, maxCount = 0, enableInspection = false)))
    void h1();

    @StudioComponent(classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "nativeLabel",
            availableChildren = @StudioAvailableChildrenInfo(
                    availableTags = @TagInfo(qualifiedName = StudioAvailableChildrenInfo.ANY_TAG, maxCount = 0)))
    void nativeLabel();

    @StudioComponent(classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "propertyFilter",
            availableChildren = @StudioAvailableChildrenInfo(
                    availableTags = @TagInfo(qualifiedName = StudioAvailableChildrenInfo.ANY_TAG, maxCount = 1)))
    void propertyFilter();

    // Elements by `tag:` and `identifier:` targets, a tag with a namespace alias, and classes
    @StudioComponent(classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "section",
            availableChildren = @StudioAvailableChildrenInfo(
                    availableTags = @TagInfo(qualifiedName = "c:chartButton", maxCount = 1)))
    void section();

    @StudioComponent(classFqn = "com.vaadin.flow.component.orderedlayout.HorizontalLayout", xmlElement = "toolbar",
            availableChildren = @StudioAvailableChildrenInfo(
                    availableClasses = {
                            @ClassInfo(qualifiedName = "io.jmix.flowui.kit.component.button.JmixButton", maxCount = 2),
                            @ClassInfo(qualifiedName = "com.vaadin.flow.component.html.Span", maxCount = 1)
                    }))
    void toolbar();

    // Tags and classes: a child of none of the classes isn't reported
    @StudioComponent(classFqn = "com.vaadin.flow.component.orderedlayout.HorizontalLayout", xmlElement = "buttonBar",
            availableChildren = @StudioAvailableChildrenInfo(
                    availableTags = @TagInfo(qualifiedName = "button", maxCount = 5),
                    availableClasses = @ClassInfo(qualifiedName = "io.jmix.flowui.kit.component.button.JmixButton", maxCount = 5)))
    void buttonBar();

    @StudioDataComponent(classFqn = "io.jmix.flowui.model.CollectionContainer", xmlElement = "collection")
    void collection();

    @StudioDataComponent(classFqn = "io.jmix.flowui.model.InstanceContainer", xmlElement = "instance")
    void instance();

    @StudioFacet(classFqn = "io.jmix.flowui.facet.UrlQueryParametersFacet", xmlElement = "urlQueryParameters")
    void urlQueryParameters();
}
