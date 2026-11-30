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
