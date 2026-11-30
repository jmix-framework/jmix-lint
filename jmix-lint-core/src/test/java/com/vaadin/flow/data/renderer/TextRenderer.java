package com.vaadin.flow.data.renderer;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.function.ValueProvider;

/** Test stub with the same name as the real type. */
public class TextRenderer<ITEM> extends ComponentRenderer<Component, ITEM> {
    public TextRenderer(ValueProvider<ITEM, String> itemLabelGenerator) {
        super(item -> null);
    }
}
