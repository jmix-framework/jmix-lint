package io.jmix.lint.fixtures.flowinjects;

import io.jmix.flowui.fragment.Fragment;
import io.jmix.flowui.fragment.FragmentDescriptor;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.Install;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

// A base class of views: its subclasses' descriptors have the components
abstract class FiBaseView extends StandardView {

    @ViewComponent
    private JmixButton subclassBtn;

    @Install(to = "subclassBtn", subject = "tooltipGenerator")
    protected String subclassBtnTooltipGenerator(Object item) {
        return "";
    }
}

// A view whose descriptor isn't found
@ViewController("fi_NoDescriptorView")
@ViewDescriptor("fi-missing-view.xml")
class FiNoDescriptorView extends StandardView {

    @ViewComponent
    private JmixButton missingBtn;

    @Install(to = "missingBtn", subject = "tooltipGenerator")
    protected String missingBtnTooltipGenerator(Object item) {
        return "";
    }
}

@FragmentDescriptor("fi-panel-fragment.xml")
class FiPanelFragment extends Fragment<JmixButton> {

    @ViewComponent
    private JmixButton panelBtn;

    @ViewComponent
    private JmixButton missingPanelBtn; // expect: JmixScreenControllerInjects

    @Install(to = "missingPanelBtn", subject = "tooltipGenerator")
    protected String missingPanelBtnTooltipGenerator(Object item) { // expect: JmixInvalidInstalledDelegate
        return "";
    }
}

// Abstract, but not a view: Jmix doesn't install its delegates
abstract class FiAbstractBean {

    @Install(to = "saveBtn", subject = "tooltipGenerator")
    protected String saveBtnTooltipGenerator(Object item) { // expect: JmixInvalidInstalledDelegate
        return "";
    }
}

// A base class of views that isn't abstract, and an interface whose default methods the views that implement it get
class FiConcreteBaseView extends StandardView {

    @Install(to = "subclassBtn", subject = "tooltipGenerator")
    protected String subclassBtnTooltipGenerator(Object item) {
        return "";
    }
}

interface FiHandlers {

    @Install(to = "subclassBtn", subject = "tooltipGenerator")
    default String subclassBtnTooltipGenerator(Object item) {
        return "";
    }
}

// Not a UI controller
class FiPlainBean {

    @Install(subject = "tooltipGenerator")
    protected String tooltipGenerator(Object item) { // expect: JmixInvalidInstalledDelegate
        return "";
    }
}
