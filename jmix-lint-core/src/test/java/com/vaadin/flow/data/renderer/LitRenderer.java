package com.vaadin.flow.data.renderer;

import com.vaadin.flow.function.ValueProvider;

/** Test stub with the same name as the real type. */
public class LitRenderer<SOURCE> extends Renderer<SOURCE> {
    public static <SOURCE> LitRenderer<SOURCE> of(String templateExpression) {
        return new LitRenderer<>();
    }

    public LitRenderer<SOURCE> withProperty(String property, ValueProvider<SOURCE, ?> provider) {
        return this;
    }
}
