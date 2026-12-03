package com.vaadin.flow.component;

import com.vaadin.flow.shared.Registration;

import java.util.EventListener;

/** Test stub with the same name as the real type: the event type is a type variable that the fields bind. */
public interface HasValue<E extends HasValue.ValueChangeEvent<V>, V> {

    Registration addValueChangeListener(ValueChangeListener<? super E> listener);

    interface ValueChangeEvent<V> {
        V getValue();
    }

    @FunctionalInterface
    interface ValueChangeListener<E extends ValueChangeEvent<?>> extends EventListener {
        void valueChanged(E event);
    }
}
