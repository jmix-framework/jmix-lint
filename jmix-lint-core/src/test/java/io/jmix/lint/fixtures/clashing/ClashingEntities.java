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

package io.jmix.lint.fixtures.clashing;

import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.JmixProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@JmixEntity
@MappedSuperclass
abstract class BaseEntity {
    @Id
    @Column(name = "ID")
    protected Long id;

    @Version
    @Column(name = "VERSION")
    protected Integer version;

    @CreatedBy
    @Column(name = "CREATED_BY")
    protected String createdBy;

    @CreatedDate
    @Column(name = "CREATED_DATE")
    protected OffsetDateTime createdDate;

    @Column(name = "NAME")
    protected String name;

    // Not attributes of a JPA class: a `transient` field and a final field
    protected transient Object cache;

    protected final List<String> audit = new ArrayList<>();

    @JmixProperty
    public String getCaption() {
        return name;
    }
}

@JmixEntity
@Entity(name = "cl_Child")
@Table(name = "CL_CHILD")
class ChildEntity extends BaseEntity {
    // Identifiers and attributes of a trait (Versioned, CreateAudit) may be declared again
    @Id
    @Column(name = "ID")
    protected Long id;

    @Version
    @Column(name = "VERSION")
    protected Integer version;

    @CreatedBy
    @Column(name = "CREATED_BY")
    protected String createdBy;

    @Column(name = "CHILD_NAME")
    protected String name; // expect: ClashingAttributeInspection

    @Column(name = "CODE")
    protected String code;

    private static String constant;

    private transient Object cache;

    private final List<String> audit = new ArrayList<>();

    // Overriding a @JmixProperty getter isn't a clash
    @JmixProperty
    @Override
    public String getCaption() {
        return code;
    }
}

@JmixEntity
@Entity(name = "cl_GrandChild")
@Table(name = "CL_GRAND_CHILD")
class GrandChildEntity extends ChildEntity {
    @Column(name = "GRAND_CODE")
    private String code; // expect: ClashingAttributeInspection
}

/** CreateAudit needs both attributes; with createdBy only, it is not a trait of the parent. */
@JmixEntity
@MappedSuperclass
abstract class PartialAuditEntity {
    @Id
    @Column(name = "ID")
    protected Long id;

    @CreatedBy
    @Column(name = "CREATED_BY")
    protected String createdBy;
}

@JmixEntity
@Entity(name = "cl_PartialChild")
@Table(name = "CL_PARTIAL_CHILD")
class PartialAuditChild extends PartialAuditEntity {
    @CreatedBy
    @Column(name = "AUTHOR")
    private String createdBy; // expect: ClashingAttributeInspection
}

class PlainBase {
    protected String name;
}

@JmixEntity
@Entity(name = "cl_FromPlain")
@Table(name = "CL_FROM_PLAIN")
class FromPlainEntity extends PlainBase {
    @Id
    @Column(name = "ID")
    private Long id;

    @Column(name = "NAME")
    private String name;
}
