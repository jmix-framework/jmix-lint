package io.jmix.lint.fixtures.flowviews;

import com.vaadin.flow.component.ClickEvent;
import io.jmix.flowui.fragment.Fragment;
import io.jmix.flowui.fragment.FragmentDescriptor;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.Subscribe;

@FragmentDescriptor("fv-customer-fragment.xml")
public class FvCustomerFragment extends Fragment<JmixButton> {

    @Subscribe("customersGrid")
    public void onCustomersGridClick(ClickEvent<JmixButton> event) {
    }
}
