package com.vaadin.flow.data.renderer;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.function.SerializableFunction;

/** Test stub with the same name as the real type. */
public class ComponentRenderer<COMPONENT extends Component, SOURCE> extends Renderer<SOURCE> {
    public ComponentRenderer(SerializableFunction<SOURCE, COMPONENT> componentFunction) {
    }
}
