package io.jmix.flowui.kit.meta.elementsgroup;

import io.jmix.flowui.kit.meta.StudioElementsGroup;
import io.jmix.flowui.kit.meta.StudioUiKit;

/** Stub of the element groups of jmix-flowui-kit. */
@StudioUiKit
public interface StudioElementsGroups {

    @StudioElementsGroup(
            elementClassFqn = "com.vaadin.flow.component.grid.Grid.Column",
            xmlElement = "columns",
            target = {"com.vaadin.flow.component.grid.Grid"})
    void columns();
}
