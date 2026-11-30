package com.vaadin.flow.component;

/** Test stub with the same name as the real type. */
public class ClickEvent<C extends Component> extends ComponentEvent<C> {
    public ClickEvent(C source) {
        super(source, true);
    }
}
