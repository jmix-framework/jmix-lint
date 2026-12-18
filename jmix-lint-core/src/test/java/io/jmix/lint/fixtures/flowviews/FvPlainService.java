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

package io.jmix.lint.fixtures.flowviews;

import com.vaadin.flow.component.ClickEvent;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.Subscribe;

/** Neither a view nor a fragment. */
@LookupComponent("grid") // expect: JmixUiControllerClassAnnotations
public class FvPlainService {

    @Subscribe("button")
    public void onButtonClick(ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }
}
