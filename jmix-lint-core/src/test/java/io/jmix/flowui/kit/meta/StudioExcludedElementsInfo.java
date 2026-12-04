package io.jmix.flowui.kit.meta;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Stub of the Studio metadata annotation of jmix-flowui-kit. */
@Retention(RetentionPolicy.CLASS)
public @interface StudioExcludedElementsInfo {

    String[] excludedClasses() default {};

    String[] excludedTags() default {};
}
