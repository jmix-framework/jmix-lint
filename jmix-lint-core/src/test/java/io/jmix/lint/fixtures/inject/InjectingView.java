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
