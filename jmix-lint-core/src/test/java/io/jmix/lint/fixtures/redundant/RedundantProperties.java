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

package io.jmix.lint.fixtures.redundant;

import io.jmix.core.entity.annotation.JmixId;
import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.JmixProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@JmixEntity
class RedundantDto {
    @JmixId
    private String id;

    @JmixProperty
    private String name; // expect: JmixRedundantAnnotation

    @JmixProperty(mandatory = true)
    private String code;

    private String note;
}

@JmixEntity(annotatedPropertiesOnly = true)
class AnnotatedOnlyDto {
    @JmixId
    private String id;

    @JmixProperty
    private String name;
}

@JmixEntity
@Entity(name = "rdn_Stored")
@Table(name = "RDN_STORED")
class StoredEntity {
    @Id
    @Column(name = "ID")
    private Long id;

    @JmixProperty
    private transient String computed;
}
