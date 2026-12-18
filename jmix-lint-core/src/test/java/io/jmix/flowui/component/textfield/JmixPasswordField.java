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

package io.jmix.flowui.component.textfield;

import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.shared.Registration;
import io.jmix.flowui.component.SupportsValidation;
import io.jmix.flowui.component.validation.Validator;

/** Test stub with the same name as the real type: a field of strings that isn't generic, its validator a wildcard. */
public class JmixPasswordField extends AbstractField<JmixPasswordField, String> implements SupportsValidation<String> {

    @Override
    public Registration addValidator(Validator<? super String> validator) {
        return null;
    }
}
