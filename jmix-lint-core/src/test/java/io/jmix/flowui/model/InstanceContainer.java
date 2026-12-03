package io.jmix.flowui.model;

import io.jmix.core.common.event.Subscription;

import java.util.EventObject;
import java.util.function.Consumer;

/** Test stub with the same name as the real type. */
public interface InstanceContainer<E> {

    Subscription addItemChangeListener(Consumer<ItemChangeEvent<E>> listener);

    class ItemChangeEvent<E> extends EventObject {
        public ItemChangeEvent(InstanceContainer<E> container) {
            super(container);
        }
    }
}
