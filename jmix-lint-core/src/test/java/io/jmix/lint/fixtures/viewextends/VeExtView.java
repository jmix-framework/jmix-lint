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

package io.jmix.lint.fixtures.viewextends;

import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.renderer.Renderer;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.view.Install;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.Supply;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

/** Its descriptor extends another, which extends a third: their components are its own. */
@ViewController("ve_ExtView")
@ViewDescriptor("ve-ext-view.xml")
@LookupComponent("baseGrid")
public class VeExtView extends StandardView {

    @ViewComponent
    private JmixButton baseBtn;

    @ViewComponent
    private JmixButton midBtn;

    @ViewComponent
    private JmixButton extBtn;

    @ViewComponent
    private CollectionContainer<VeOrder> ordersDc;

    @ViewComponent
    private JmixButton missingBtn; // expect: JmixScreenControllerInjects

    @ViewComponent
    private JmixButton lazyBaseBtn; // expect: JmixScreenControllerInjects

    @Subscribe("baseBtn")
    public void onBaseBtnClick(ClickEvent<JmixButton> event) {
    }

    @Subscribe("missingBtn")
    public void onMissingBtnClick(ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }

    @Install(to = "baseGrid", subject = "tooltipGenerator")
    protected String baseGridTooltipGenerator(VeOrder order) {
        return "";
    }

    @Install(to = "missingGrid", subject = "tooltipGenerator")
    protected String missingGridTooltipGenerator(VeOrder order) { // expect: JmixInvalidInstalledDelegate, expect: JmixInvalidInstalledDelegate
        return "";
    }

    // Renderers of columns of the grid of the descriptor it extends
    @Supply(to = "baseGrid.number", subject = "renderer")
    protected Renderer<VeOrder> baseGridNumberRenderer() {
        return new ComponentRenderer<>(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
    }

    @Supply(to = "baseGrid.total", subject = "renderer")
    protected Renderer<VeOrder> baseGridTotalRenderer() {
        return new ComponentRenderer<>(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
    }

    @Supply(to = "baseGrid.note", subject = "renderer")
    protected Renderer<VeOrder> baseGridNoteRenderer() {
        return new ComponentRenderer<>(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
    }

    @Supply(to = "baseGrid.status", subject = "renderer")
    protected Renderer<VeOrder> baseGridStatusRenderer() {
        return new ComponentRenderer<>(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
    }
}

@ViewController("ve_OtherExtView")
@ViewDescriptor("ve-ext-view.xml")
@LookupComponent("missingGrid") // expect: JmixUiControllerClassAnnotations
class VeOtherExtView extends StandardView {
}

/** Its descriptor extends one of a library, which the module's resources don't have. */
@ViewController("ve_LibExtView")
@ViewDescriptor("ve-lib-ext-view.xml")
class VeLibExtView extends StandardView {

    @ViewComponent
    private JmixButton libBtn;

    @ViewComponent
    private JmixButton missingLibBtn;
}
