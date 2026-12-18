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

package io.jmix.lint.fixtures.inject

import io.jmix.flowui.kit.component.button.JmixButton
import io.jmix.flowui.view.ViewComponent
import org.springframework.beans.factory.annotation.Autowired

open class InjectingViewKt {
    @Autowired
    lateinit var service: CustomerServiceKt

    @ViewComponent
    private lateinit var button: JmixButton

    private var plain: CustomerServiceKt? = null

    fun onInit(other: JmixButton) {
        service = CustomerServiceKt() // expect: JmixReassignmentInjectVariable
        button = other // expect: JmixReassignmentInjectVariable
        plain = CustomerServiceKt()
    }
}

open class PrivateInjectKt {
    @Autowired
    private lateinit var priv: CustomerServiceKt

    // An initializer isn't an assignment, as in Studio
    @Autowired(required = false)
    var withDefault: CustomerServiceKt = CustomerServiceKt()

    // A function named like a setter, written in the source, assigns
    fun setPriv(value: CustomerServiceKt) {
        priv = value // expect: JmixReassignmentInjectVariable
    }

    // An object assigns a private property through a synthetic accessor
    fun reset(): Runnable = object : Runnable {
        override fun run() {
            priv = CustomerServiceKt() // expect: JmixReassignmentInjectVariable
        }
    }
}

class CallerKt {
    // A call of a function named like a setter isn't an assignment
    fun poke(target: PrivateInjectKt) {
        target.setPriv(CustomerServiceKt())
        target.withDefault = CustomerServiceKt() // expect: JmixReassignmentInjectVariable
    }
}

open class CustomerServiceKt
