package io.jmix.lint.fixtures.repository;

import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.repository.JmixDataRepository;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.CrudRepository;

import java.util.List;
import java.util.UUID;

@JmixEntity
@Entity
class RepoOrder {
    @Id
    private UUID id;
}

@JmixEntity
@Entity
class RepoCounter {
    @Id
    private long id;
}

interface RepoOrderRepository extends JmixDataRepository<RepoOrder, UUID> {
    Page<RepoOrder> findByNumber(String number); // expect: JmixRepositoryPageableParameterMissing

    Page<RepoOrder> findByStatus(String status, Pageable pageable);

    List<RepoOrder> findByName(String name);

    @SuppressWarnings("rawtypes")
    Page findRaw(String value);
}

interface WrongIdRepository extends JmixDataRepository<RepoOrder, Long> { // expect: JmixRepositoryIdType
}

interface RepoCounterRepository extends JmixDataRepository<RepoCounter, Long> {
}

interface BaseRepository<E> extends JmixDataRepository<E, String> {
}

interface ViaBaseRepository extends BaseRepository<RepoOrder> { // expect: JmixRepositoryIdType
}

interface GenericRepository<E, ID> extends JmixDataRepository<E, ID> {
}

interface SpringOrderRepository extends CrudRepository<RepoOrder, Integer> { // expect: JmixRepositoryIdType
    Page<RepoOrder> findByNumber(String number);
}
