package com.vaadin.flow.component;

import java.util.EventListener;

/** Test stub with the same name as the real type. */
@FunctionalInterface
public interface ComponentEventListener<T extends ComponentEvent<?>> extends EventListener {
    void onComponentEvent(T event);
}
