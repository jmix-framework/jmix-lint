package io.jmix.core.repository;

import org.springframework.data.repository.CrudRepository;

/** Test stub with the same name as the real type. */
public interface JmixDataRepository<T, ID> extends CrudRepository<T, ID> {

    T create();

    io.jmix.core.DataManager getDataManager();
}
