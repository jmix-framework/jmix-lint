package io.jmix.lint.fixtures.flowinstalls;

import io.jmix.flowui.fragment.Fragment;
import io.jmix.flowui.kit.component.button.JmixButton;

import java.util.function.Consumer;

/** A fragment with a delegate of its own, which Jmix installs to its instance. */
public class FdFragment extends Fragment<JmixButton> {

    public void setChangeHandler(Consumer<String> changeHandler) {
    }
}
