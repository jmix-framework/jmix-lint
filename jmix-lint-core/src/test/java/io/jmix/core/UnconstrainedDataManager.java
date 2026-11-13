package io.jmix.core;

/** Test stub with the same name as the real type. */
public interface UnconstrainedDataManager {
    <E> E save(E entity);

    EntitySet save(Object... entities);

    EntitySet save(SaveContext saveContext);

    <E> E create(Class<E> entityClass);
}
