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

package io.jmix.lint.fixtures.planattrs;

import io.jmix.core.annotation.DeletedBy;
import io.jmix.core.annotation.DeletedDate;
import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.metamodel.annotation.DependsOnProperties;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.JmixProperty;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@JmixEntity(name = "pa_Customer")
@Entity
class PaCustomer {
    @JmixGeneratedValue
    @Id
    private UUID id;

    @Version
    private Integer version;

    // Generated, but not loaded with the id, which is a UUID
    @JmixGeneratedValue
    private UUID token;

    @CreatedBy
    private String createdBy;

    @CreatedDate
    private OffsetDateTime createdDate;

    @InstanceName
    private String name;

    private String email;

    @ManyToOne
    private PaGroup group;

    @OneToMany(mappedBy = "customer")
    private List<PaOrder> orders;

    @Embedded
    private PaAddress address;

    // Computed: with nothing it depends on, with properties of which the fetch plan loads one, and with one it doesn't
    @Transient
    @JmixProperty
    private String note;

    @JmixProperty
    @DependsOnProperties({"name", "email"})
    public String getFullName() {
        return name + " " + email;
    }

    @JmixProperty
    @DependsOnProperties({"address"})
    public String getLocation() {
        return address == null ? null : address.city;
    }

    // Computed references: Jmix loads nothing under them by the fetch plan, only what they depend on
    @JmixProperty
    @DependsOnProperties({"group"})
    public PaGroup getMainGroup() {
        return group;
    }

    @JmixProperty
    @DependsOnProperties({"orders"})
    public PaOrder getLastOrder() {
        return orders == null || orders.isEmpty() ? null : orders.get(orders.size() - 1);
    }
}

@JmixEntity(name = "pa_Group")
@Entity
class PaGroup {
    @Id
    private UUID id;

    @InstanceName
    private String title;

    @Version
    private Long version;

    private String code;

    @DeletedDate
    private OffsetDateTime deletedDate;

    @DeletedBy
    private String deletedBy;

    // Depends on a property of the group, not of the entity that refers to it
    @JmixProperty
    @DependsOnProperties({"title"})
    public String getDisplayName() {
        return title;
    }
}

@JmixEntity(name = "pa_Order")
@Entity
class PaOrder {
    @Id
    private UUID id;

    @InstanceName
    private String number;

    private BigDecimal total;

    @DeletedBy
    private String deletedBy;

    @ManyToOne
    private PaCustomer customer;
}

@JmixEntity
@Embeddable
class PaAddress {
    String city;

    String street;
}

@JmixEntity
@Embeddable
class PaKey {
    private String region;

    private Integer code;
}

@JmixEntity(name = "pa_Keyed")
@Entity
class PaKeyed {
    @EmbeddedId
    private PaKey id;

    @JmixGeneratedValue
    private UUID uuid;

    private String name;
}
