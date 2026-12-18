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

package io.jmix.lint.fixtures.planrefs;

import io.jmix.core.metamodel.annotation.DependsOnProperties;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

import java.math.BigDecimal;
import java.util.UUID;

@JmixEntity
@Entity
class PrOrder {
    @Id
    private UUID id;

    @InstanceName
    private String number;

    private BigDecimal total;

    @ManyToOne
    private PrCustomer customer;
}

@JmixEntity
@Entity
class PrGroup {
    @Id
    private UUID id;

    @InstanceName
    private String title;
}

@JmixEntity
@Embeddable
class PrAddress {
    private String city;
}

enum PrStatus {
    ACTIVE, CLOSED
}

/** Its instance name is made of a reference: the built-in fetch plans load the reference too. */
@JmixEntity
@Entity
class PrLine {
    @Id
    private UUID id;

    @ManyToOne
    private PrProduct product;

    private Integer quantity;

    @ManyToOne
    private PrOrder order;

    @InstanceName
    @DependsOnProperties({"product", "quantity"})
    public String getDisplayName() {
        return product + " x " + quantity;
    }
}

@JmixEntity
@Entity
class PrProduct {
    @Id
    private UUID id;

    @InstanceName
    private String name;

    @ManyToOne
    private PrGroup supplier;
}
