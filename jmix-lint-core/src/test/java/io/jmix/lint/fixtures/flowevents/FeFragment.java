package io.jmix.lint.fixtures.flowevents;

import com.vaadin.flow.component.ComponentEvent;
import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.shared.Registration;
import io.jmix.flowui.fragment.Fragment;
import io.jmix.flowui.kit.component.button.JmixButton;

public class FeFragment extends Fragment<JmixButton> {

    public Registration addMyEventListener(ComponentEventListener<MyEvent> listener) {
        return null;
    }

    public static class MyEvent extends ComponentEvent<FeFragment> {
        public MyEvent(FeFragment source) {
            super(source, false);
        }
    }
}
