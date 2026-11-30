package io.jmix.core;

/** Test stub with the same name as the real type. */
public interface UnconstrainedDataManager {
    <E> E save(E entity);

    EntitySet save(Object... entities);

    EntitySet save(SaveContext saveContext);

    /** Since Jmix 2.6. */
    void saveWithoutReload(Object... entities);

    <E> E create(Class<E> entityClass);
    <E> FluentLoader<E> load(Class<E> entityClass);
}
