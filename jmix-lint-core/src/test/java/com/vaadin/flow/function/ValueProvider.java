package com.vaadin.flow.function;

/** Test stub with the same name as the real type. */
@FunctionalInterface
public interface ValueProvider<SOURCE, TARGET> {
    TARGET apply(SOURCE source);
}
