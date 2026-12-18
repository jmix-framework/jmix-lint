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

import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.kit.component.button.JmixButton;

/** Grids held in parameters, local variables and getters, outside a view. */
public class GrGridHelpers {

    private DataGrid<GrOrder> reportGrid;

    public DataGrid<GrOrder> getReportGrid() {
        return reportGrid;
    }

    // Parameters of the same name in different methods are different grids: two renderers each
    protected void initOrders(DataGrid<GrOrder> grid) {
        grid.addComponentColumn(order -> new JmixButton());
        grid.addComponentColumn(order -> new JmixButton());
    }

    protected void initLines(DataGrid<GrOrder> grid) {
        grid.addComponentColumn(order -> new JmixButton());
        grid.addComponentColumn(order -> new JmixButton());
    }

    // A variable captured by a lambda or an anonymous class is the same grid
    protected void initCaptured(DataGrid<GrOrder> captured) {
        captured.addComponentColumn(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
        captured.addComponentColumn(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
        Runnable later = () -> captured.addComponentColumn(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
        Runnable anonymous = new Runnable() {
            @Override
            public void run() {
                captured.addComponentColumn(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
            }
        };
    }

    // A getter and the field it reads are one grid
    protected void initReport() {
        reportGrid.addComponentColumn(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
        getReportGrid().addComponentColumn(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
        getReportGrid().addComponentColumn(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
        getReportGrid().addComponentColumn(order -> new JmixButton()); // expect: JmixTooManyComponentRenderersInGrid
    }
}
