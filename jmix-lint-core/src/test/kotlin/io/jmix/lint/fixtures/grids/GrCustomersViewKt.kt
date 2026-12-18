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

import com.vaadin.flow.data.renderer.ComponentRenderer
import com.vaadin.flow.data.renderer.LitRenderer
import com.vaadin.flow.data.renderer.TextRenderer
import io.jmix.core.DataManager
import io.jmix.flowui.component.grid.DataGrid
import io.jmix.flowui.kit.component.button.JmixButton
import io.jmix.flowui.view.StandardView
import io.jmix.flowui.view.ViewComponent
import io.jmix.flowui.view.ViewController
import io.jmix.flowui.view.ViewDescriptor

@ViewController("gr_Customers")
@ViewDescriptor("gr-customers-view.xml")
class GrCustomersViewKt(private val dataManager: DataManager, private val repository: GrOrderRepository) : StandardView() {

    @ViewComponent
    private lateinit var customersGrid: DataGrid<GrOrder>

    fun initColumns() {
        customersGrid.addColumn(ComponentRenderer { _: GrOrder -> JmixButton() }) // expect: JmixTooManyComponentRenderersInGrid
        customersGrid.addColumn(ComponentRenderer { _: GrOrder -> JmixButton() }) // expect: JmixTooManyComponentRenderersInGrid
        customersGrid.addComponentColumn { _ -> JmixButton() } // expect: JmixTooManyComponentRenderersInGrid
        customersGrid.addComponentColumn { _ -> JmixButton() } // expect: JmixTooManyComponentRenderersInGrid
    }

    fun initRenderers(grid: DataGrid<GrOrder>) {
        grid.addColumn(TextRenderer { order: GrOrder -> dataManager.load(GrOrder::class.java).list().toString() + order.number }) // expect: JmixDataLoadInGridColumnRenderer
        grid.addColumn(LitRenderer.of<GrOrder>("<b>\${item.number}</b>").withProperty("number") { repository.findAll() }) // expect: JmixDataLoadInGridColumnRenderer
        grid.addColumn(TextRenderer { order: GrOrder -> repository.save(order).number })
    }
}
