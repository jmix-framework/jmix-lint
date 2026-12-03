package io.jmix.flowui.kit.action;

import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.shared.Registration;

/** Test stub with the same name as the real type. */
public interface Action {
    Registration addActionPerformedListener(ComponentEventListener<ActionPerformedEvent> listener);
}
