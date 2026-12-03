package io.jmix.flowui.component.textfield;

import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.shared.Registration;
import io.jmix.flowui.component.SupportsValidation;
import io.jmix.flowui.component.validation.Validator;

/** Test stub with the same name as the real type: its value change event comes from the type variables it binds. */
public class TypedTextField<V> extends AbstractField<TypedTextField<V>, V> implements SupportsValidation<V> {

    @Override
    public Registration addValidator(Validator<? super V> validator) {
        return null;
    }
}
