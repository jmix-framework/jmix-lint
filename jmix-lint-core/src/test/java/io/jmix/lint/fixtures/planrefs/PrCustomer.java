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

import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.JmixProperty;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@JmixEntity(name = "pr_Customer")
@Entity
public class PrCustomer {
    @JmixGeneratedValue
    @Id
    private UUID id;

    // Version and the complete audit of creation are traits; the modification audit is incomplete
    @Version
    private Integer version;

    @CreatedBy
    private String createdBy;

    @CreatedDate
    private OffsetDateTime createdDate;

    @LastModifiedBy
    private String lastModifiedBy;

    @InstanceName
    private String name;

    private String email;

    private int rank;

    private PrStatus status;

    @ManyToOne
    private PrGroup group;

    @OneToMany(mappedBy = "customer")
    private List<PrOrder> orders;

    // A wildcard: Jmix takes its upper bound
    @OneToMany(mappedBy = "customer")
    private List<? extends PrOrder> archivedOrders;

    @Embedded
    private PrAddress address;

    @ElementCollection
    private List<String> tags;

    @Transient
    @JmixProperty
    private String note;

    @JmixProperty
    public PrGroup getComputed() {
        return group;
    }
}
