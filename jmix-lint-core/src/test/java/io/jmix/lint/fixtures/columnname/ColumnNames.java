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

package io.jmix.lint.fixtures.columnname;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.Table;

import java.util.List;

@JmixEntity
@Entity(name = "cn_Document")
@Table(name = "CN_DOCUMENT")
class Document {
    @Id
    @Column(name = "ID")
    private Long id;

    @Column(name = "TITLE")
    private String title; // expect: JmixEntityColumnName

    @Column(name = "TITLE")
    private String caption; // expect: JmixEntityColumnName

    @Column(name = "title")
    private String lowerCase;

    // A read-only copy of a column is a valid mapping
    @Column(name = "CODE")
    private String code;

    @Column(name = "CODE", insertable = false, updatable = false)
    private String codeCopy;

    @ElementCollection
    @Column(name = "VALUE")
    private List<String> tags;

    @ElementCollection
    @Column(name = "VALUE")
    private List<String> notes;
}

@JmixEntity
@Entity(name = "cn_Shape")
@Table(name = "CN_SHAPE")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "KIND") // expect: JmixEntityColumnName
class Shape {
    @Id
    @Column(name = "ID")
    private Long id;

    @Column(name = "KIND")
    private String kind; // expect: JmixEntityColumnName
}

/** A read-only column may map the discriminator column. */
@JmixEntity
@Entity(name = "cn_Animal")
@Table(name = "CN_ANIMAL")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "SPECIES")
class Animal {
    @Id
    @Column(name = "ID")
    private Long id;

    @Column(name = "SPECIES", insertable = false, updatable = false)
    private String species;
}

/** The discriminator column is DTYPE by default; Studio reports the attribute only. */
@JmixEntity
@Entity(name = "cn_Vehicle")
@Table(name = "CN_VEHICLE")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn
class Vehicle {
    @Id
    @Column(name = "ID")
    private Long id;

    @Column(name = "DTYPE")
    private String type; // expect: JmixEntityColumnName
}
