package io.jmix.lint.fixtures.flowviews;

import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.ComponentEvent;
import io.jmix.flowui.kit.action.ActionPerformedEvent;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.InstanceContainer;
import io.jmix.flowui.view.Install;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.StandardListView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.Target;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

import java.util.Collections;
import java.util.List;

@ViewController("fv_Order.list")
@ViewDescriptor("fv-order-list-view.xml")
@LookupComponent("ordersDataGrid")
public class FvOrderListView extends StandardListView<FvOrder> {

    @Subscribe("createBtn")
    public void onCreateBtnClick(ClickEvent<JmixButton> event) {
    }

    @Subscribe("missingBtn")
    public void onMissingBtnClick(ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }

    @Subscribe(value = "missingBtn", required = false)
    public void onOptionalBtnClick(ClickEvent<JmixButton> event) {
    }

    @Subscribe("firstTabBtn")
    public void onFirstTabBtnClick(ClickEvent<JmixButton> event) {
    }

    @Subscribe("lazyBtn")
    public void onLazyBtnClick(ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }

    @Subscribe("ordersDataGrid.create")
    public void onOrdersDataGridCreate(ActionPerformedEvent event) {
    }

    @Subscribe(id = "ordersDc", target = Target.DATA_CONTAINER)
    public void onOrdersDcItemChange(InstanceContainer.ItemChangeEvent<FvOrder> event) {
    }

    @Subscribe(id = "missingDl", target = Target.DATA_LOADER)
    public void onMissingDlPreLoad(ItemChangeEvent event) { // expect: JmixInvalidEventHandler
    }

    @Subscribe
    public void onInit(ItemChangeEvent event) {
    }

    @Subscribe("createBtn")
    public String onCreateBtnClickReturning(ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
        return "";
    }

    @Subscribe("createBtn")
    public void onCreateBtnClickTwice(ClickEvent<JmixButton> event, int count) { // expect: JmixInvalidEventHandler
    }

    @Subscribe("createBtn")
    public void onCreateBtnText(String text) { // expect: JmixInvalidEventHandler
    }

    @Subscribe("createBtn")
    public void onCreateBtnAbstractEvent(AbstractEvent event) { // expect: JmixInvalidEventHandler
    }

    @Install(to = "delegatedDl", target = Target.DATA_LOADER)
    protected List<FvCustomer> delegatedDlLoadDelegate(Object loadContext) {
        return Collections.emptyList();
    }

    public static class ItemChangeEvent extends ComponentEvent<JmixButton> {
        public ItemChangeEvent(JmixButton source) {
            super(source, false);
        }
    }

    public abstract static class AbstractEvent extends ComponentEvent<JmixButton> {
        public AbstractEvent(JmixButton source) {
            super(source, false);
        }
    }
}
