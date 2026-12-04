package io.jmix.flowui.kit.meta;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Stub of the Studio metadata annotation of jmix-flowui-kit, which has CLASS retention, with its defaults. */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.METHOD)
public @interface StudioElement {
    String identifier() default "";

    String classFqn() default "";

    String xmlElement() default "";

    String xmlns() default "";

    String xmlnsAlias() default "";

    String[] target() default {};

    String[] unsupportedTarget() default {};

    boolean unlimitedCount() default true;

    StudioAvailableChildrenInfo availableChildren() default @StudioAvailableChildrenInfo();
}
