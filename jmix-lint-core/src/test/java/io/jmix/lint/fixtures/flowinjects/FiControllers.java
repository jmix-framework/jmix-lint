/*
 * Copyright 2026 Haulmont.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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

    @Install(to = "subclassBtn", subject = "labelGenerator")
    protected String subclassBtnLabelGenerator(Object item) {
        return "";
    }
}

// A view whose descriptor isn't found
@ViewController("fi_NoDescriptorView")
@ViewDescriptor("fi-missing-view.xml")
class FiNoDescriptorView extends StandardView {

    @ViewComponent
    private JmixButton missingBtn;

    @Install(to = "missingBtn", subject = "labelGenerator")
    protected String missingBtnLabelGenerator(Object item) {
        return "";
    }
}

@FragmentDescriptor("fi-panel-fragment.xml")
class FiPanelFragment extends Fragment<JmixButton> {

    @ViewComponent
    private JmixButton panelBtn;

    @ViewComponent
    private JmixButton missingPanelBtn; // expect: JmixScreenControllerInjects

    @Install(to = "missingPanelBtn", subject = "labelGenerator")
    protected String missingPanelBtnLabelGenerator(Object item) { // expect: JmixInvalidInstalledDelegate, expect: JmixInvalidInstalledDelegate
        return "";
    }
}

// Abstract, but not a view: Jmix doesn't install its delegates
abstract class FiAbstractBean {

    @Install(to = "saveBtn", subject = "labelGenerator")
    protected String saveBtnLabelGenerator(Object item) { // expect: JmixInvalidInstalledDelegate
        return "";
    }
}

// A base class of views that isn't abstract, and an interface whose default methods the views that implement it get
class FiConcreteBaseView extends StandardView {

    @Install(to = "subclassBtn", subject = "labelGenerator")
    protected String subclassBtnLabelGenerator(Object item) {
        return "";
    }
}

interface FiHandlers {

    @Install(to = "subclassBtn", subject = "labelGenerator")
    default String subclassBtnLabelGenerator(Object item) {
        return "";
    }
}

// Not a UI controller, without the installation point its blank target, the class, would have
class FiPlainBean {

    @Install(subject = "labelGenerator")
    protected String labelGenerator(Object item) { // expect: JmixInvalidInstalledDelegate, expect: JmixInvalidInstalledDelegate
        return "";
    }
}
