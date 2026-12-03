package io.jmix.flowui.kit.action;

import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.shared.Registration;

public class BaseAction implements Action {

    @Override
    public Registration addActionPerformedListener(ComponentEventListener<ActionPerformedEvent> listener) {
        return null;
    }
}
