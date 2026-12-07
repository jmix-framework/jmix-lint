package io.jmix.flowui.component.grid;

import com.vaadin.flow.component.ComponentEvent;

/** Test stub with the same name as the real type. */
public class DataGridColumnVisibilityChangedEvent<E> extends ComponentEvent<DataGridColumn<E>> {
    public DataGridColumnVisibilityChangedEvent(DataGridColumn<E> source, boolean fromClient, boolean visible) {
        super(source, fromClient);
    }
}
