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
