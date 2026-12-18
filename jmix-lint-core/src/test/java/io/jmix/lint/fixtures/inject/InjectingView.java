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

package io.jmix.lint.fixtures.inject;

import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.ViewComponent;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

class InjectingView {
    @Autowired
    private CustomerService service;

    @ViewComponent
    private JmixButton button;

    @Resource
    private Object resource;

    @Autowired
    private int count;

    private CustomerService plain;

    // An initializer isn't an assignment, as in Studio
    @Autowired(required = false)
    private List<String> optional = new ArrayList<>();

    @Autowired
    private Object nulled = null;

    void onInit() {
        service = new CustomerService(); // expect: JmixReassignmentInjectVariable
        this.button = null; // expect: JmixReassignmentInjectVariable
        plain = new CustomerService();
        count = 1;
        Runnable reset = () -> resource = null; // expect: JmixReassignmentInjectVariable
        reset.run();
        optional = new ArrayList<>(); // expect: JmixReassignmentInjectVariable
    }

    // A setter assigns too, as in Studio
    void setService(CustomerService service) {
        this.service = service; // expect: JmixReassignmentInjectVariable
    }
}

class ChildView extends InjectingView {
    @Autowired
    protected CustomerService inherited;
}

class GrandChildView extends ChildView {
    void onInit() {
        inherited = null; // expect: JmixReassignmentInjectVariable
    }
}

class CustomerService {
}
