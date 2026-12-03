package io.jmix.flowui.kit.meta.component;

import io.jmix.flowui.kit.meta.StudioComponent;
import io.jmix.flowui.kit.meta.StudioDataComponent;
import io.jmix.flowui.kit.meta.StudioFacet;
import io.jmix.flowui.kit.meta.StudioProperty;
import io.jmix.flowui.kit.meta.StudioPropertyGroups;
import io.jmix.flowui.kit.meta.StudioUiKit;

/** Stub of the components of jmix-flowui-kit; the generic component describes its class inline, as Jmix 2.x does. */
@StudioUiKit
public interface StudioComponents {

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
            xmlns = "http://jmix.io/schema/charts/ui")
    void chartButton();

    @StudioDataComponent(classFqn = "io.jmix.flowui.model.CollectionContainer", xmlElement = "collection")
    void collection();

    @StudioDataComponent(classFqn = "io.jmix.flowui.model.InstanceContainer", xmlElement = "instance")
    void instance();

    @StudioFacet(classFqn = "io.jmix.flowui.facet.UrlQueryParametersFacet", xmlElement = "urlQueryParameters")
    void urlQueryParameters();
}
