package com.vaadin.flow.component.details;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentEvent;
import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.function.SerializableFunction;
import com.vaadin.flow.shared.Registration;

/** Test stub named like the real type, with two listeners of one event type, which the subject tells apart. */
public class Details extends Component {

    public Registration addOpenedChangeListener(ComponentEventListener<OpenedChangeEvent> listener) {
        return null;
    }

    public Registration addToggleListener(ComponentEventListener<OpenedChangeEvent> listener) {
        return null;
    }

    // A setter that returns the component, which Studio doesn't take for an installation point
    public Details setSummaryGenerator(SerializableFunction<Details, String> summaryGenerator) {
        return this;
    }

    public static class OpenedChangeEvent extends ComponentEvent<Details> {
        public OpenedChangeEvent(Details source, boolean fromClient) {
            super(source, fromClient);
        }
    }
}
