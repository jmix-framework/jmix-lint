package io.jmix.lint.fixtures.viewextends;

import com.vaadin.flow.component.ClickEvent;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

/** Its descriptor repeats elements of the one it extends, which Jmix merges into them. */
@ViewController("ve_MergeView")
@ViewDescriptor("ve-merge-view.xml")
public class VeMergeView extends StandardView {

    @ViewComponent
    private JmixButton firstBtn;

    // In the tab that the parent makes lazy
    @ViewComponent
    private JmixButton lazyBaseBtn; // expect: JmixScreenControllerInjects

    @Subscribe("lazyBaseBtn")
    public void onLazyBaseBtnClick(ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }
}
