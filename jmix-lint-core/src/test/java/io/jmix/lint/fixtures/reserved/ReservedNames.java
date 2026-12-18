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

package io.jmix.lint.fixtures.reserved;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@JmixEntity
@Entity(name = "rsv_Order")
@Table(name = "ORDER") // expect: JmixReservedEntityAnnotationName
class OrderTable {
    @Id
    @Column(name = "ID")
    private Long id;
}

@JmixEntity
@Entity(name = "Select") // expect: JmixReservedEntityAnnotationName
@Table(name = "RSV_SELECT")
class SelectEntity {
    @Id
    @Column(name = "ID")
    private Long id;
}

/** Compared in upper case: "user" is reserved in PostgreSQL. */
@JmixEntity
@Entity(name = "rsv_Customer")
@Table(name = "user") // expect: JmixReservedEntityAnnotationName
class Customer {
    @Id
    @Column(name = "ID")
    private Long id;
}

@JmixEntity
@Entity(name = "rsv_Fine")
@Table(name = "RSV_FINE")
class FineEntity {
    @Id
    @Column(name = "ID")
    private Long id;
}

/** The entity name defaults to the class name, which isn't checked. */
@JmixEntity
@Entity
@Table(name = "RSV_DEFAULT")
class Group {
    @Id
    @Column(name = "ID")
    private Long id;
}
