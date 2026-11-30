package io.jmix.lint.fixtures.flowviews;

import io.jmix.flowui.view.EditedEntityContainer;
import io.jmix.flowui.view.StandardDetailView;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

@ViewController("fv_Order.detail")
@ViewDescriptor(path = "fv-order-detail-view.xml")
@EditedEntityContainer("orderDc")
public class FvOrderDetailView extends StandardDetailView<FvOrder> {
}
