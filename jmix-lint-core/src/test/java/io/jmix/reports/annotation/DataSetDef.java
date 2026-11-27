package io.jmix.reports.annotation;

import io.jmix.reports.entity.DataSetType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Test stub with the same name as the Jmix annotation. */
@Target(ElementType.ANNOTATION_TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface DataSetDef {
    String name() default "";

    DataSetType type() default DataSetType.GROOVY;

    String query() default "";
}
