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
