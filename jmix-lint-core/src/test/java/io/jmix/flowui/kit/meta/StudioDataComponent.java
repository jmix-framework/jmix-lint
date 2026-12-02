package io.jmix.flowui.kit.meta;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Stub of the Studio metadata annotation of jmix-flowui-kit, which has CLASS retention. */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.METHOD)
public @interface StudioDataComponent {
    String classFqn() default "";

    String xmlElement() default "";
}
