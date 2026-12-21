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

package io.jmix.lint.fixtures.indexmissing;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.AssociationOverride;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

@JmixEntity
@MappedSuperclass
abstract class AuditedEntity {
    @Id
    @Column(name = "ID")
    protected Long id;

    @Column(name = "CREATED_DATE")
    protected OffsetDateTime createdDate;
}

@JmixEntity
@Embeddable
class GeoPoint {
    @Column(name = "LAT")
    private Double lat;
}

@JmixEntity
@Embeddable
class Address {
    @Column(name = "CITY")
    private String city;

    @Column(name = "STREET")
    private String street;

    @Embedded
    private GeoPoint point;

    @JoinColumn(name = "COUNTRY_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private IndexedCustomer country;
}

@JmixEntity
@Entity(name = "im_Customer")
@Table(name = "IM_CUSTOMER")
class IndexedCustomer {
    @Id
    @Column(name = "ID")
    private Long id;
}

@JmixEntity
@Entity(name = "im_Order")
@Table(name = "IM_ORDER", indexes = {
        @Index(name = "IDX_IM_ORDER_CUSTOMER", columnList = "CUSTOMER_ID"),
        @Index(name = "IDX_IM_ORDER_OWNER", columnList = "owner_id"),
        @Index(name = "IDX_IM_ORDER_NOTE", columnList = "NOTE"),
        @Index(name = "IDX_IM_ORDER_CREATED", columnList = "CREATED_DATE DESC"),
        @Index(name = "IDX_IM_ORDER_CITY", columnList = "DELIVERY_CITY"),
        @Index(name = "IDX_IM_ORDER_LAT", columnList = "DELIVERY_LAT"),
        @Index(name = "IDX_IM_ORDER_COUNTRY", columnList = "DELIVERY_COUNTRY_ID"),
        @Index(name = "IDX_IM_ORDER_QUOTED", columnList = "\"group\""),
        @Index(name = "IDX_IM_ORDER_RAW_LAT", columnList = "LAT"), // expect: JmixIndexOfMissingColumn
        @Index(name = "IDX_IM_ORDER_MISSING", columnList = "MISSING_COLUMN"), // expect: JmixIndexOfMissingColumn
        @Index(name = "IDX_IM_ORDER_PAIR", columnList = "NOTE, NO_SUCH_COLUMN") // expect: JmixIndexOfMissingColumn
}, uniqueConstraints = {
        @UniqueConstraint(name = "UK_IM_ORDER_NUMBER", columnNames = {"NUMBER_", "CUSTOMER_ID"}),
        @UniqueConstraint(name = "UK_IM_ORDER_ABSENT", columnNames = {"NUMBER_", "ABSENT_COLUMN"}) // expect: JmixIndexOfMissingColumn
})
class IndexedOrder extends AuditedEntity {
    @JoinColumn(name = "CUSTOMER_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private IndexedCustomer customer;

    // Default join column: owner_ID
    @ManyToOne(fetch = FetchType.LAZY)
    private IndexedCustomer owner;

    // Default column: note
    private String note;

    @Column(name = "NUMBER_")
    private String number;

    @Column(name = "\"group\"")
    private String group;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "city", column = @Column(name = "DELIVERY_CITY")),
            @AttributeOverride(name = "street", column = @Column(name = "DELIVERY_STREET")),
            @AttributeOverride(name = "point.lat", column = @Column(name = "DELIVERY_LAT"))
    })
    @AssociationOverride(name = "country", joinColumns = @JoinColumn(name = "DELIVERY_COUNTRY_ID"))
    private Address address;

    @OneToMany(mappedBy = "order")
    private List<IndexedLine> lines;
}

@JmixEntity
@Entity(name = "im_Line")
@Table(name = "IM_LINE")
class IndexedLine {
    @Id
    @Column(name = "ID")
    private Long id;

    @JoinColumn(name = "ORDER_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private IndexedOrder order;
}

@JmixEntity
@Entity(name = "im_Vehicle")
@Table(name = "IM_VEHICLE")
@Inheritance(strategy = InheritanceType.JOINED)
class Vehicle {
    @Id
    @Column(name = "ID")
    private Long id;
}

/** In a JOINED subclass the identifier's column is the @PrimaryKeyJoinColumn. */
@JmixEntity
@Entity(name = "im_Truck")
@Table(name = "IM_TRUCK", indexes = @Index(name = "IDX_IM_TRUCK", columnList = "TRUCK_ID, LOAD_"))
@PrimaryKeyJoinColumn(name = "TRUCK_ID")
class Truck extends Vehicle {
    @Column(name = "LOAD_")
    private Integer load;
}

/** A discriminator column is a column of the root's table, though no attribute maps it. */
@JmixEntity
@Entity(name = "im_Shape")
@Table(name = "IM_SHAPE", indexes = @Index(name = "IDX_IM_SHAPE_KIND", columnList = "KIND"))
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "KIND")
class Shape {
    @Id
    @Column(name = "ID")
    private Long id;
}

/** `JOINED` without Hibernate: EclipseLink's default discriminator column `DTYPE`. */
@JmixEntity
@Entity(name = "im_Animal")
@Table(name = "IM_ANIMAL", indexes = @Index(name = "IDX_IM_ANIMAL_DTYPE", columnList = "DTYPE"))
@Inheritance(strategy = InheritanceType.JOINED)
class Animal {
    @Id
    @Column(name = "ID")
    private Long id;
}

/** `SINGLE_TABLE` by default, with no child: no discriminator column. */
@JmixEntity
@Entity(name = "im_Lonely")
@Table(name = "IM_LONELY", indexes = @Index(name = "IDX_IM_LONELY_DTYPE", columnList = "DTYPE")) // expect: JmixIndexOfMissingColumn
class Lonely {
    @Id
    @Column(name = "ID")
    private Long id;
}

/**
 * The column of an element collection is in its collection table, not in the owner's, as Studio's DDL generation
 * has it.
 */
@JmixEntity
@Entity(name = "im_Tagged")
@Table(name = "IM_TAGGED", indexes = {
        @Index(name = "IDX_IM_TAGGED_NAME", columnList = "NAME"),
        @Index(name = "IDX_IM_TAGGED_TAGS", columnList = "TAGS"), // expect: JmixIndexOfMissingColumn
        @Index(name = "IDX_IM_TAGGED_LABEL", columnList = "LABEL_VALUE") // expect: JmixIndexOfMissingColumn
}, uniqueConstraints = @UniqueConstraint(name = "UK_IM_TAGGED", columnNames = {"NAME", "STAMPS"})) // expect: JmixIndexOfMissingColumn
class Tagged {
    @Id
    @Column(name = "ID")
    private Long id;

    @Column(name = "NAME")
    private String name;

    @ElementCollection
    @CollectionTable(name = "IM_TAGGED_TAGS", joinColumns = @JoinColumn(name = "TAGGED_ID"))
    private List<String> tags;

    @ElementCollection
    @CollectionTable(name = "IM_TAGGED_LABELS", joinColumns = @JoinColumn(name = "TAGGED_ID"))
    @Column(name = "LABEL_VALUE")
    private List<String> labels;

    @ElementCollection
    private Set<Integer> stamps;
}
