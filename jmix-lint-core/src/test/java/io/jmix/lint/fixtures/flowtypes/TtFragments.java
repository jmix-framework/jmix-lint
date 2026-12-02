package io.jmix.lint.fixtures.flowtypes;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import io.jmix.flowui.fragment.Fragment;
import io.jmix.flowui.fragment.FragmentDescriptor;

/** Its content is a vbox, a VerticalLayout. */
@FragmentDescriptor("tt-address-fragment.xml")
class TtAddressFragment extends Fragment<VerticalLayout> {
}

@FragmentDescriptor("tt-wrong-fragment.xml")
class TtWrongFragment extends Fragment<HorizontalLayout> { // expect: JmixFlowViewController
}

// A superclass of the content's class
@FragmentDescriptor("tt-address-fragment.xml")
class TtComponentFragment extends Fragment<Component> {
}

// A type variable isn't compared
@FragmentDescriptor("tt-wrong-fragment.xml")
class TtGenericFragment<T extends Component> extends Fragment<T> {
}

// Not directly a fragment
@FragmentDescriptor("tt-wrong-fragment.xml")
class TtSubFragment extends TtAddressFragment {
}

// The kits don't describe the content
@FragmentDescriptor("tt-unknown-fragment.xml")
class TtUnknownFragment extends Fragment<HorizontalLayout> {
}
