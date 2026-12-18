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

package io.jmix.lint.fixtures.flowviews

import com.vaadin.flow.component.ClickEvent
import io.jmix.flowui.kit.component.button.JmixButton
import io.jmix.flowui.view.EditedEntityContainer
import io.jmix.flowui.view.Install
import io.jmix.flowui.view.LookupComponent
import io.jmix.flowui.view.StandardListView
import io.jmix.flowui.view.Subscribe
import io.jmix.flowui.view.Target
import io.jmix.flowui.view.ViewController
import io.jmix.flowui.view.ViewDescriptor

@ViewController("fv_Customer.list")
@ViewDescriptor("fv-customer-list-view.xml")
@LookupComponent("customersDataGrid")
class FvCustomerListViewKt : StandardListView<FvCustomer>() {

    @Subscribe("saveKtBtn")
    fun onSaveKtBtnClick(event: ClickEvent<JmixButton>) {
    }

    @Subscribe("missingKtBtn")
    fun onMissingKtBtnClick(event: ClickEvent<JmixButton>) { // expect: JmixInvalidEventHandler
    }

    @Subscribe("saveKtBtn")
    fun onSaveKtBtnClickCounting(event: ClickEvent<JmixButton>): Int = 1 // expect: JmixInvalidEventHandler

    @Install(to = "customersDl", target = Target.DATA_LOADER)
    private fun customersDlLoadDelegate(loadContext: Any): List<FvCustomer> = emptyList()
}

/** Neither a view nor a fragment. */
@EditedEntityContainer("customerDc") // expect: JmixUiControllerClassAnnotations
class FvCustomerHelperKt
