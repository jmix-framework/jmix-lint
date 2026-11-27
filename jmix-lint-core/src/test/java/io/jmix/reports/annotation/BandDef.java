package io.jmix.reports.annotation;

import io.jmix.reports.entity.Orientation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Test stub with the same name as the Jmix annotation. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(RepeatableBandDef.class)
public @interface BandDef {
    String name() default "";

    boolean root() default false;

    String parent() default "";

    Orientation orientation() default Orientation.HORIZONTAL;

    boolean streaming() default false;

    DataSetDef[] dataSets() default {};
}
