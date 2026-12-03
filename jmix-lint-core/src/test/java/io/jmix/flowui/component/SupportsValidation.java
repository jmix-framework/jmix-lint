package io.jmix.flowui.component;

import com.vaadin.flow.shared.Registration;
import io.jmix.flowui.component.validation.Validator;

/** Test stub with the same name as the real type: a delegate with a wildcard bounded by the field's type variable. */
public interface SupportsValidation<V> {

    Registration addValidator(Validator<? super V> validator);
}
