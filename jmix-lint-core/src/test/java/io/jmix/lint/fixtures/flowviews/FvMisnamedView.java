package io.jmix.lint.fixtures.flowviews;

import io.jmix.flowui.view.EditedEntityContainer;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.StandardDetailView;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

/** Names ids that its descriptor, the one of the detail view, doesn't have. */
@ViewController("fv_Order.misnamed")
@ViewDescriptor("/io/jmix/lint/fixtures/flowviews/fv-order-detail-view.xml")
@EditedEntityContainer("missingDc") // expect: JmixUiControllerClassAnnotations
@LookupComponent("missingGrid") // expect: JmixUiControllerClassAnnotations
public class FvMisnamedView extends StandardDetailView<FvOrder> {
}
