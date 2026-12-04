package io.jmix.flowui.kit.meta;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Stub of the Studio metadata annotation of jmix-flowui-kit, which has CLASS retention, with its defaults. */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.METHOD)
public @interface StudioActionsGroup {
    String identifier() default "";

    String actionClassFqn() default "";

    String xmlElement() default "actions";

    String xmlns() default "";

    String[] target() default {};

    String[] unsupportedTarget() default {};

    StudioExcludedElementsInfo excludedElementsInfo() default @StudioExcludedElementsInfo;
}
