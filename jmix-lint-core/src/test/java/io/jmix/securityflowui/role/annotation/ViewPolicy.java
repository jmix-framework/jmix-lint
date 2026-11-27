package io.jmix.securityflowui.role.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Test stub with the same name as the Jmix annotation. */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(ViewPolicyContainer.class)
public @interface ViewPolicy {
    String[] viewIds() default {};

    Class<?>[] viewClasses() default {};
}
