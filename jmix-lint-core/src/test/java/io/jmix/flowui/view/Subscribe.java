package io.jmix.flowui.view;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Test stub with the same name and members as the Jmix annotation. */
@java.lang.annotation.Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Subscribe {
    String value() default "";
    String id() default "";
    Target target() default Target.COMPONENT;
    String subject() default "";
    boolean required() default true;
}
