package io.jmix.core.entity.annotation;

import io.jmix.core.DeletePolicy;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Test stub with the same name and members as the Jmix annotation. */
@Target({ElementType.FIELD, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface OnDeleteInverse {
    DeletePolicy value();
}
