package io.jmix.lint.fixtures.flowviews;

import com.vaadin.flow.component.ClickEvent;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;

/** Abstract, but not a view: Jmix doesn't subscribe its handlers. */
abstract class FvAbstractService {

    @Subscribe("button")
    public void onButtonClick(ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }
}

/** A base class of views that isn't abstract: its subclasses inherit the handler. */
class FvConcreteBaseView extends StandardView {

    @Subscribe("saveBtn")
    public void onSaveBtnClick(ClickEvent<JmixButton> event) {
    }
}

/** The views that implement it get its default methods. */
interface FvHandlers {

    @Subscribe("saveBtn")
    default void onSaveBtnClick(ClickEvent<JmixButton> event) {
    }
}
