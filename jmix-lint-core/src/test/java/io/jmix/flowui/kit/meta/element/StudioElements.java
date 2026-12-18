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

package io.jmix.flowui.kit.meta.element;

import io.jmix.flowui.kit.meta.StudioElement;
import io.jmix.flowui.kit.meta.StudioUiKit;

/** Stub of the elements of jmix-flowui-kit, by the classes they can be inside; nested classes by canonical name. */
@StudioUiKit
public interface StudioElements {

    @StudioElement(classFqn = "io.jmix.flowui.model.CollectionLoader", xmlElement = "loader",
            target = "io.jmix.flowui.model.CollectionContainer")
    void collectionLoader();

    @StudioElement(classFqn = "io.jmix.flowui.model.InstanceLoader", xmlElement = "loader",
            target = "io.jmix.flowui.model.InstanceContainer", unsupportedTarget = "io.jmix.flowui.model.CollectionContainer")
    void instanceLoader();

    @StudioElement(classFqn = "com.vaadin.flow.component.tabs.Tab", xmlElement = "tab",
            target = {"com.vaadin.flow.component.tabs.Tabs", "io.jmix.flowui.component.tabsheet.JmixTabSheet"})
    void tab();

    // Columns of a grid, which Jmix 3.0.3's kit gives no target; a grid may have one editor actions column
    @StudioElement(classFqn = "io.jmix.flowui.component.grid.DataGridColumn", xmlElement = "column")
    void column();

    @StudioElement(classFqn = "io.jmix.flowui.kit.component.grid.EditorActionsColumn", xmlElement = "editorActionsColumn",
            unlimitedCount = false)
    void editorActionsColumn();

    @StudioElement(classFqn = "com.vaadin.flow.component.formlayout.FormLayout.FormItem", xmlElement = "formItem",
            target = "com.vaadin.flow.component.formlayout.FormLayout")
    void formItem();

    // Two elements of one name and different classes, inside no class: neither is taken
    @StudioElement(classFqn = "io.jmix.flowui.kit.component.button.JmixButton", xmlElement = "item")
    void buttonItem();

    @StudioElement(classFqn = "io.jmix.flowui.component.textfield.TypedTextField", xmlElement = "item")
    void fieldItem();

    // Elements of a component named by its tag; one of them named by its identifier has an element of its own
    @StudioElement(classFqn = "com.vaadin.flow.component.shared.Tooltip", xmlElement = "tooltip", target = "tag:section",
            unlimitedCount = false)
    void sectionTooltip();

    @StudioElement(classFqn = "io.jmix.flowui.kit.component.ComponentIcon", xmlElement = "icon", target = "tag:section")
    void sectionIcon();

    @StudioElement(classFqn = "io.jmix.flowui.kit.component.ComponentIcon", xmlElement = "uploadIcon", target = "tag:section")
    void sectionUploadIcon();

    // An element with the name of a component
    @StudioElement(xmlElement = "footer", target = "tag:section")
    void sectionFooter();

    // A chain of elements below a section deeper than two levels, with an element limited to one and one with the
    // name of a component at the bottom
    @StudioElement(identifier = "sectionFace", classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "face",
            target = "tag:section")
    void sectionFace();

    @StudioElement(identifier = "faceRing", classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "ring",
            target = "identifier:sectionFace")
    void faceRing();

    @StudioElement(identifier = "ringHub", classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "hub",
            target = "identifier:faceRing")
    void ringHub();

    @StudioElement(xmlElement = "pin", target = "identifier:ringHub", unlimitedCount = false)
    void hubPin();

    @StudioElement(xmlElement = "footer", target = "identifier:ringHub")
    void hubFooter();

    // An element of every component but a section
    @StudioElement(classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "note",
            target = "com.vaadin.flow.component.Component", unsupportedTarget = "tag:section", unlimitedCount = false)
    void note();

    @StudioElement(identifier = "sectionPrefix", classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "prefix",
            target = "tag:section")
    void sectionPrefix();

    @StudioElement(classFqn = "com.vaadin.flow.component.html.Span", xmlElement = "slot", target = "identifier:sectionPrefix",
            unlimitedCount = false)
    void prefixSlot();
}
