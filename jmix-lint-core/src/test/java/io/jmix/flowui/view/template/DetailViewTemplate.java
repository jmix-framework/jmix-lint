package io.jmix.flowui.view.template;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Test stub with the same name as the Jmix 3.0 annotation. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface DetailViewTemplate {
    String viewId() default "";
    String parentMenu() default "";
    String title() default "";
}
