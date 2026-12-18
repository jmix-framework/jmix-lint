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

package io.jmix.lint.fixtures.entitynames;

import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.Store;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.util.UUID;

// Two DTO entities: Jmix 3.1 fails to start, earlier versions register the second in place of the first
@JmixEntity(name = "en_Dto") // expect: JmixUniqueEntityName
class EnDto {
}

@JmixEntity(name = "en_Dto") // expect: JmixUniqueEntityName
class EnOtherDto {
}

// Two JPA entities of one data store: EclipseLink fails to start
@JmixEntity
@Entity(name = "en_Order") // expect: JmixUniqueEntityName
class EnOrder {
    @Id
    UUID id;
}

@JmixEntity
@Entity(name = "en_Order") // expect: JmixUniqueEntityName
class EnOtherOrder {
    @Id
    UUID id;
}

// JPA entities of two data stores, each a persistence unit of its own
@JmixEntity
@Entity(name = "en_Report") // expect: JmixUniqueEntityName
class EnReport {
    @Id
    UUID id;
}

@JmixEntity
@Store(name = "archive")
@Entity(name = "en_Report") // expect: JmixUniqueEntityName
class EnArchivedReport {
    @Id
    UUID id;
}
