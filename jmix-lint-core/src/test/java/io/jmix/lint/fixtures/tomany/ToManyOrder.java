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

package io.jmix.lint.fixtures.tomany;

import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.eclipselink.lazyloading.NotInstantiatedList;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@JmixEntity
@Entity(name = "tm_Order")
@Table(name = "TM_ORDER")
class ToManyOrder {
    @Id
    @Column(name = "ID")
    private Long id;

    @OneToMany(mappedBy = "order")
    private List<ToManyLine> lines = new ArrayList<>(); // expect: JmixToManyCollectionInitialization

    @ManyToMany
    private Set<ToManyLine> tags = new HashSet<>(); // expect: JmixToManyCollectionInitialization

    @OneToMany(mappedBy = "order")
    private List<ToManyLine> lazy = new NotInstantiatedList<>();

    @OneToMany(mappedBy = "order")
    private LinkedHashSet<ToManyLine> ordered = new LinkedHashSet<>();

    @OneToMany(mappedBy = "order")
    private List<ToManyLine> empty = Collections.emptyList();

    @OneToMany(mappedBy = "order")
    private List<ToManyLine> plain;

    // The value comes from one of two branches: not a call to report
    @OneToMany(mappedBy = "order")
    private List<ToManyLine> conditional = System.currentTimeMillis() > 0 ? null : new ArrayList<>();

    @OneToMany(mappedBy = "order")
    private List<ToManyLine> assigned;

    @Column(name = "NOTES")
    private List<String> notes = new ArrayList<>();

    ToManyOrder() {
        assigned = new ArrayList<>();
    }

    ToManyOrder(Long id) {
        this.id = id;
    }
}

@JmixEntity
@Entity(name = "tm_Line")
@Table(name = "TM_LINE")
class ToManyLine {
    @Id
    @Column(name = "ID")
    private Long id;

    @ManyToOne
    private ToManyOrder order;
}
