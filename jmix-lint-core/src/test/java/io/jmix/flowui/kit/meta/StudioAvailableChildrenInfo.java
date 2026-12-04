package io.jmix.flowui.kit.meta;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Stub of the Studio metadata annotation of jmix-flowui-kit, with its defaults. */
@Retention(RetentionPolicy.CLASS)
public @interface StudioAvailableChildrenInfo {

    String ANY_TAG = "${ANY_TAG}";

    String ANY_CLASS = "${ANY_CLASS}";

    TagInfo[] availableTags() default {};

    ClassInfo[] availableClasses() default {};

    int totalChildrenCount() default Integer.MAX_VALUE;

    @interface TagInfo {
        String qualifiedName();

        long maxCount();

        boolean enableInspection() default true;
    }

    @interface ClassInfo {
        String qualifiedName();

        long maxCount();

        boolean enableInspection() default true;
    }
}
