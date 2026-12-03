package io.jmix.flowui.model;

import io.jmix.core.LoadContext;
import io.jmix.core.common.event.Subscription;

import java.util.EventObject;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Test stub with the same name as the real type. */
@InstallSubject("loadDelegate")
public interface CollectionLoader<E> extends DataLoader {

    Subscription addPreLoadListener(Consumer<PreLoadEvent<E>> listener);

    void setLoadDelegate(Function<LoadContext<E>, List<E>> delegate);

    class PreLoadEvent<E> extends EventObject {
        public PreLoadEvent(CollectionLoader<E> loader) {
            super(loader);
        }
    }
}
