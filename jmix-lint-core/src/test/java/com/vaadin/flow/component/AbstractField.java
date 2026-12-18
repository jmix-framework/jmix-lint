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
