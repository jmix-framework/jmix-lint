/*
 * Copyright 2026 Haulmont.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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
