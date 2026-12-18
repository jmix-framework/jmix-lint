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

package io.jmix.lint.fixtures.idmissing;

import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.entity.annotation.JmixId;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Table;

import java.util.UUID;

@JmixEntity
@Entity
@Table(name = "NO_ID")
class NoIdEntity { // expect: JmixEntityIdMissing
    @Column(name = "NAME")
    private String name;
}

@JmixEntity
@MappedSuperclass
class BaseWithId {
    @Id
    @Column(name = "ID")
    private UUID id;
}

@JmixEntity
@Entity
class InheritedIdEntity extends BaseWithId {
    @Column(name = "NAME")
    private String name;
}

@JmixEntity
@Embeddable
class AddressWithoutId {
    @Column(name = "CITY")
    private String city;
}

@JmixEntity
class DtoWithoutId { // expect: JmixEntityIdMissing
    private String name;
}

// The id that the hint of the entities without one names
@JmixEntity
@Entity
class OwnIdEntity {
    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;
}

@JmixEntity
class DtoWithJmixId {
    @JmixId
    private UUID id;
}
