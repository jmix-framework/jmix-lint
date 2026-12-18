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

package io.jmix.lint.fixtures.grids;

import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.renderer.LitRenderer;
import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.data.renderer.TextRenderer;
import io.jmix.core.DataManager;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Supply;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

import java.util.function.Supplier;

@ViewController("gr_Orders")
@ViewDescriptor("gr-orders-view.xml")
public class GrOrdersView extends StandardView {

    @ViewComponent
    private DataGrid<GrOrder> ordersGrid;

    @ViewComponent
    private DataGrid<GrOrder> linesGrid;

    private DataManager dataManager;

    private GrOrderRepository repository;

    protected void initColumns() {
        ordersGrid.addColumn(new ComponentRenderer<>(order -> new JmixButton())); // expect: JmixTooManyComponentRenderersInGrid
        ordersGrid.addComponentColumn(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
        // Not counted: not a ComponentRenderer, and a renderer passed through a variable
        ordersGrid.addColumn(new TextRenderer<>(order -> order.number));
        ComponentRenderer<JmixButton, GrOrder> renderer = new ComponentRenderer<>(order -> new JmixButton());
        ordersGrid.addColumn(renderer);
        // Another grid, and the same grid held in a variable of another name: one renderer each
        linesGrid.addComponentColumn(order -> new JmixButton());
        DataGrid<GrOrder> grid = ordersGrid;
        grid.addComponentColumn(order -> new JmixButton());
    }

    @Supply(to = "ordersGrid.status", subject = "renderer")
    protected Renderer<GrOrder> ordersGridStatusRenderer() {
        return new ComponentRenderer<>(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
    }

    @Supply(to = "ordersGrid.total", subject = "renderer")
    protected Renderer<GrOrder> ordersGridTotalRenderer() {
        Supplier<Renderer<GrOrder>> factory = () -> new ComponentRenderer<>(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
        return factory.get();
    }

    // Not counted: not a grid of the descriptor, another subject
    @Supply(to = "saveBtn.icon", subject = "renderer")
    protected Renderer<GrOrder> saveBtnRenderer() {
        return new ComponentRenderer<>(order -> new JmixButton());
    }

    @Supply(to = "ordersGrid.customer", subject = "tooltipGenerator")
    protected Renderer<GrOrder> ordersGridTooltip() {
        return new ComponentRenderer<>(order -> new JmixButton());
    }

    protected void initRenderers() {
        linesGrid.addColumn(new TextRenderer<>(order -> dataManager.load(GrOrder.class).list().toString())); // expect: JmixDataLoadInGridColumnRenderer
        linesGrid.addColumn(LitRenderer.<GrOrder>of("<b>${item.number}</b>")
                .withProperty("number", order -> repository.findById(order.id))); // expect: JmixDataLoadInGridColumnRenderer
        linesGrid.addColumn(new TextRenderer<>(order -> {
            Supplier<Object> nested = () -> repository.findAll(); // expect: JmixDataLoadInGridColumnRenderer
            return String.valueOf(nested.get());
        }));
        // A component column is a ComponentRenderer
        linesGrid.addComponentColumn(order -> {
            dataManager.load(GrOrder.class).list(); // expect: JmixDataLoadInGridColumnRenderer
            return new JmixButton();
        });
        // Not reported: a write, a method reference, an entity created by a repository, a repository's
        // DataManager, a value provider, and a load outside the lambda
        linesGrid.addColumn(new TextRenderer<>(order -> String.valueOf(repository.save(order))));
        linesGrid.addColumn(new TextRenderer<>(this::loadNumber));
        linesGrid.addColumn(new TextRenderer<>(order -> String.valueOf(repository.create())));
        linesGrid.addColumn(new TextRenderer<>(order -> String.valueOf(repository.getDataManager())));
        linesGrid.addColumn(order -> repository.findAll());
        String loaded = dataManager.load(GrOrder.class).list().toString();
        linesGrid.addColumn(new TextRenderer<>(order -> loaded));
    }

    private String loadNumber(GrOrder order) {
        return dataManager.load(GrOrder.class).list().toString();
    }
}
