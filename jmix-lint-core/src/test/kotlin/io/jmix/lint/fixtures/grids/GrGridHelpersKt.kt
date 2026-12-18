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

package io.jmix.lint.fixtures.grids

import io.jmix.flowui.component.grid.DataGrid
import io.jmix.flowui.kit.component.button.JmixButton

/** Grids held in properties, parameters and receivers, outside a view. */
class GrGridHelpersKt(private val repository: GrOrderRepository) {

    // Not private: the class reads it through its getter
    lateinit var reportGrid: DataGrid<GrOrder>

    fun initReport() {
        reportGrid.addComponentColumn { _ -> JmixButton() } // expect: JmixTooManyComponentRenderersInGrid
        reportGrid.addComponentColumn { _ -> JmixButton() } // expect: JmixTooManyComponentRenderersInGrid
        reportGrid.addComponentColumn { _ -> JmixButton() } // expect: JmixTooManyComponentRenderersInGrid
        reportGrid.addComponentColumn { _ -> JmixButton() } // expect: JmixTooManyComponentRenderersInGrid
    }

    // Parameters of the same name in different functions are different grids: two renderers each
    fun initOrders(grid: DataGrid<GrOrder>) {
        grid.addComponentColumn { _ -> JmixButton() }
        grid.addComponentColumn { _ -> JmixButton() }
    }

    fun initLines(grid: DataGrid<GrOrder>) {
        grid.addComponentColumn { _ -> JmixButton() }
        grid.addComponentColumn { _ -> JmixButton() }
    }

    // A variable captured by a lambda that isn't inlined is the same grid
    fun initCaptured(captured: DataGrid<GrOrder>) {
        captured.addComponentColumn { _ -> JmixButton() } // expect: JmixTooManyComponentRenderersInGrid
        captured.addComponentColumn { _ -> JmixButton() } // expect: JmixTooManyComponentRenderersInGrid
        val later = Runnable {
            captured.addComponentColumn { _ -> JmixButton() } // expect: JmixTooManyComponentRenderersInGrid
            captured.addComponentColumn { _ -> JmixButton() } // expect: JmixTooManyComponentRenderersInGrid
        }
        later.run()
    }

    // Not counted: calls without a receiver in the source, as in Studio
    fun initApplied(applied: DataGrid<GrOrder>) {
        applied.apply {
            addComponentColumn { _ -> JmixButton() }
            addComponentColumn { _ -> JmixButton() }
            addComponentColumn { _ -> JmixButton() }
            addComponentColumn { _ -> JmixButton() }
        }
    }

    fun initLoads(grid: DataGrid<GrOrder>) {
        grid.addComponentColumn { _ -> repository.findAll(); JmixButton() } // expect: JmixDataLoadInGridColumnRenderer
        // Not reported: an entity created by a repository, a repository's DataManager, a value provider
        grid.addColumn(com.vaadin.flow.data.renderer.TextRenderer { _: GrOrder -> repository.create().toString() })
        grid.addColumn(com.vaadin.flow.data.renderer.TextRenderer { _: GrOrder -> repository.dataManager.toString() })
        grid.addColumn { _: GrOrder -> repository.findAll() }
    }
}
