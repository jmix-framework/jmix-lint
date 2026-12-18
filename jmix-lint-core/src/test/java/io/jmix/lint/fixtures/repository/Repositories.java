/*
 * Copyright 2026 Haulmont.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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
