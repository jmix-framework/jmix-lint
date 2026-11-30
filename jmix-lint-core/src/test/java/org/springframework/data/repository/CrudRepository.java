package org.springframework.data.repository;

/** Test stub with the same name as the real type. */
public interface CrudRepository<T, ID> extends Repository<T, ID> {
    <S extends T> S save(S entity);
    java.util.Optional<T> findById(ID id);
    Iterable<T> findAll();
}
