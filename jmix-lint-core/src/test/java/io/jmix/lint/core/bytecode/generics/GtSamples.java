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

package io.jmix.lint.core.bytecode.generics;

import java.io.Serializable;
import java.util.EventListener;
import java.util.EventObject;
import java.util.function.Function;

/** Generic types for the tests of the generic signatures, shaped like Vaadin's value fields and Jmix's grids. */
public class GtSamples {
}

class GtValueEvent<V> extends EventObject {
    GtValueEvent(Object source) {
        super(source);
    }
}

interface GtListener<E> extends EventListener {
    void onEvent(E event);
}

interface GtHasValue<E extends GtValueEvent<V>, V> {
    Object addValueListener(GtListener<? super E> listener);
}

abstract class GtField<C, V> implements GtHasValue<GtField.ChangeEvent<C, V>, V> {

    static class ChangeEvent<C, V> extends GtValueEvent<V> {
        ChangeEvent(Object source) {
            super(source);
        }
    }

    public void setRenderer(GtFunction<C, String> renderer) {
    }
}

class GtTextField extends GtField<GtTextField, String> {
    @Override
    public Object addValueListener(GtListener<? super ChangeEvent<GtTextField, String>> listener) {
        return null;
    }
}

class GtRawField extends GtField {
    @Override
    public Object addValueListener(GtListener listener) {
        return null;
    }
}

interface GtFunction<T, R> extends Function<T, R>, Serializable {
}

interface GtBoundedListener<T extends GtValueEvent<?>> {
    void on(T event);
}

interface GtTwoMethods {
    void first();

    void second();
}

// Studio counts abstract methods by name, so an abstract equals makes a second one
interface GtComparing<T> {
    int compare(T first, T second);

    boolean equals(Object other);
}

interface GtWithDefault<T> {
    void accept(T value);

    default void other() {
    }
}

class GtArrays {
    public int[][] matrix(String[] names, java.util.List<? extends Number>[] lists) {
        return null;
    }
}
