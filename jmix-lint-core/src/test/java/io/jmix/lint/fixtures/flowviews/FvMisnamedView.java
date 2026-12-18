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
