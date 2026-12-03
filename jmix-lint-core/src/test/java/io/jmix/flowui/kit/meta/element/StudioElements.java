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

    // A column of a grid, which Jmix 3.0.3's kit gives no target
    @StudioElement(classFqn = "io.jmix.flowui.component.grid.DataGridColumn", xmlElement = "column")
    void column();

    @StudioElement(classFqn = "com.vaadin.flow.component.formlayout.FormLayout.FormItem", xmlElement = "formItem",
            target = "com.vaadin.flow.component.formlayout.FormLayout")
    void formItem();

    // Two elements of one name and different classes, inside no class: neither is taken
    @StudioElement(classFqn = "io.jmix.flowui.kit.component.button.JmixButton", xmlElement = "item")
    void buttonItem();

    @StudioElement(classFqn = "io.jmix.flowui.component.textfield.TypedTextField", xmlElement = "item")
    void fieldItem();
}
