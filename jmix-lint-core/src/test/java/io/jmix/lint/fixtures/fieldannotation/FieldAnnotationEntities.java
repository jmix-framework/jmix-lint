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

package io.jmix.lint.fixtures.fieldannotation;

import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.JmixProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Transient;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@JmixEntity
@Entity
class PlainFieldEntity {
    private static final long serialVersionUID = 1L;

    @Id
    private UUID id;

    @Column(name = "NAME")
    private String name;

    private String plain; // expect: JmixEntityFieldWithoutAnnotation

    @NotNull
    private String validatedOnly; // expect: JmixEntityFieldWithoutAnnotation

    @Transient
    @JmixProperty
    private String computed;

    private transient Object cache;
}

@JmixEntity
@MappedSuperclass
class PlainFieldBase {
    @Id
    private UUID id;

    private String note; // expect: JmixEntityFieldWithoutAnnotation
}

@JmixEntity
class PlainDto {
    private String plain;
}
