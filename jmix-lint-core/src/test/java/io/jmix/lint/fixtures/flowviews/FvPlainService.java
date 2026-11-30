package io.jmix.lint.fixtures.flowviews;

import com.vaadin.flow.component.ClickEvent;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.Subscribe;

/** Neither a view nor a fragment. */
@LookupComponent("grid") // expect: JmixUiControllerClassAnnotations
public class FvPlainService {

    @Subscribe("button")
    public void onButtonClick(ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }
}
