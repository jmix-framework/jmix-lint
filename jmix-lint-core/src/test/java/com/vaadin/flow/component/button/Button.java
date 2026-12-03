package com.vaadin.flow.component.button;

import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.function.SerializableFunction;
import com.vaadin.flow.shared.Registration;

/** Test stub with the same name as the real type, with the members of the real one that the tests need. */
public class Button extends Component {

    public Registration addClickListener(ComponentEventListener<ClickEvent<Button>> listener) {
        return null;
    }

    public void setLabelGenerator(SerializableFunction<Button, String> labelGenerator) {
    }
}
