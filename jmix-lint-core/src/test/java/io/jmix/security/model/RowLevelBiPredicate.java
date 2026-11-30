package io.jmix.security.model;

/** Test stub with the same name as the real type. */
@FunctionalInterface
public interface RowLevelBiPredicate<T, U> {
    boolean test(T entity, U context);
}
