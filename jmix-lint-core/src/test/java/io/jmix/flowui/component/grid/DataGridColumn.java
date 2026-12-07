package io.jmix.flowui.component.grid;

import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.shared.Registration;

/** Test stub with the same name as the real type. */
public class DataGridColumn<E> extends Grid.Column<E> {

    // An event that Grid.Column doesn't have
    public Registration addColumnVisibilityChangedListener(
            ComponentEventListener<DataGridColumnVisibilityChangedEvent<E>> listener) {
        return null;
    }
}
