package io.jmix.security.role.annotation;

import io.jmix.security.model.EntityAttributePolicyAction;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Test stub with the same name as the Jmix annotation. */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(EntityAttributePolicyContainer.class)
public @interface EntityAttributePolicy {
    Class<?> entityClass() default void.class;

    String entityName() default "";

    String[] attributes();

    EntityAttributePolicyAction action();
}
