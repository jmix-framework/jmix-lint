package com.vaadin.flow.component;

import java.util.EventObject;

/** Test stub with the same name as the real type. */
public class ComponentEvent<T extends Component> extends EventObject {
    public ComponentEvent(T source, boolean fromClient) {
        super(source);
    }
}
