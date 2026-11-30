package io.jmix.lint.fixtures.flowviews;

import com.vaadin.flow.component.ClickEvent;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.EditedEntityContainer;
import io.jmix.flowui.view.StandardDetailView;
import io.jmix.flowui.view.Subscribe;

/** A base class of detail views without a descriptor of its own: its ids are those of its subclasses. */
@EditedEntityContainer("entityDc")
public abstract class FvBaseView<E> extends StandardDetailView<E> {

    @Subscribe("saveBtn")
    public void onSaveBtnClick(ClickEvent<JmixButton> event) {
    }
}
