package io.jmix.security.model;

/** Test stub with the same name as the real type. */
@FunctionalInterface
public interface RowLevelPredicate<T> {
    boolean test(T entity);
}
