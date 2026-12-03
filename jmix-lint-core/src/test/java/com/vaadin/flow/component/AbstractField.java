package com.vaadin.flow.component;

import com.vaadin.flow.shared.Registration;

/** Test stub with the same name as the real type. */
public abstract class AbstractField<C extends AbstractField<C, T>, T> extends Component
        implements HasValue<AbstractField.ComponentValueChangeEvent<C, T>, T> {

    @Override
    public Registration addValueChangeListener(ValueChangeListener<? super ComponentValueChangeEvent<C, T>> listener) {
        return null;
    }

    public static class ComponentValueChangeEvent<C extends Component, V> extends ComponentEvent<C>
            implements HasValue.ValueChangeEvent<V> {

        public ComponentValueChangeEvent(C source, boolean fromClient) {
            super(source, fromClient);
        }

        @Override
        public V getValue() {
            return null;
        }
    }
}
