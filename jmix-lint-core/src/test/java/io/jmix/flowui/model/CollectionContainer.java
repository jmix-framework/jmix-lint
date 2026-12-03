package io.jmix.flowui.model;

import io.jmix.core.common.event.Subscription;

import java.util.EventObject;
import java.util.function.Consumer;

/** Test stub with the same name as the real type. */
public interface CollectionContainer<E> extends InstanceContainer<E> {

    Subscription addCollectionChangeListener(Consumer<CollectionChangeEvent<E>> listener);

    class CollectionChangeEvent<E> extends EventObject {
        public CollectionChangeEvent(CollectionContainer<E> container) {
            super(container);
        }
    }
}
