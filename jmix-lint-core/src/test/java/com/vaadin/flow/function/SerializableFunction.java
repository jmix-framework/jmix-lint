package com.vaadin.flow.function;

import java.io.Serializable;
import java.util.function.Function;

/** Test stub with the same name as the real type: its abstract method is the JDK's `Function.apply`. */
@FunctionalInterface
public interface SerializableFunction<T, R> extends Function<T, R>, Serializable {
}
