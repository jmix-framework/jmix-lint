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

package io.jmix.lint.fixtures.apiusage;

import io.jmix.lint.fixtures.apiusage.api.ExperimentalService;
import io.jmix.lint.fixtures.apiusage.api.InternalMarker;
import io.jmix.lint.fixtures.apiusage.api.InternalService;
import io.jmix.lint.fixtures.apiusage.api.PublicService;
import io.jmix.lint.fixtures.apiusage.impl.ImplHelper;

import java.util.List;

@InternalMarker // expect: JmixInternalElementUsage
class Usages extends InternalService implements Runnable { // expect: JmixInternalElementUsage
    private InternalService service; // expect: JmixInternalElementUsage
    private ExperimentalService experimental; // expect: JmixExperimentalElementUsage
    private ImplHelper helper; // expect: JmixInternalElementUsage
    private List<InternalService> services;
    private PublicService publicService;

    Usages(InternalService injected) { // expect: JmixInternalElementUsage
        this.service = injected;
    }

    Usages(PublicService first,
           ExperimentalService second) { // expect: JmixExperimentalElementUsage
        this.publicService = first;
    }

    Object anonymous() {
        Object anonymous = new InternalService() { // expect: JmixInternalElementUsage
        };
        return anonymous;
    }

    InternalService getService() { // expect: JmixInternalElementUsage
        return service;
    }

    void use(PublicService input, ExperimentalService other) { // expect: JmixExperimentalElementUsage
        InternalService local = service; // expect: JmixInternalElementUsage
        // Calls aren't checked, as in Studio
        InternalService.call();
        ImplHelper.help();
        publicService.internalMethod();
        Runnable task = () -> {
            ImplHelper inner = new ImplHelper(); // expect: JmixInternalElementUsage
            inner.toString();
        };
        task.run();
    }

    @InternalMarker // expect: JmixInternalElementUsage
    @Override
    public void run() {
    }

    // Two uses of a type are two findings
    void pair(InternalService first, InternalService second) { // expect: JmixInternalElementUsage expect: JmixInternalElementUsage
    }

    // The constructor of an anonymous class takes the captured variable, which nothing on its line names
    Runnable captured() {
        InternalService captured = service; // expect: JmixInternalElementUsage
        return new Runnable() {
            public void run() {
                System.out.println(captured);
            }
        };
    }

    // A variable declared without a value is reported at its declaration
    void late() {
        InternalService late; // expect: JmixInternalElementUsage
        System.out.println();
        late = service;
        late.toString();
    }
}

// The component and the implicit canonical constructor are one use
record InternalRecord(InternalService service) { // expect: JmixInternalElementUsage
}
