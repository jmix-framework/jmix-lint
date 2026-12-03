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
