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

package io.jmix.lint.fixtures.instancename;

import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;

import java.util.UUID;

@JmixEntity
@Entity
class NamelessEntity { // expect: JmixInstanceName
    @Id
    private UUID id;

    @Column(name = "CODE")
    private String code;

    // Listed after code: name first
    @Column(name = "NAME")
    private String name;

    // Not a String: not listed
    @Column(name = "AMOUNT")
    private Integer amount;
}

@JmixEntity
@Entity
class NamedByField {
    @Id
    private UUID id;

    @InstanceName
    @Column(name = "NAME")
    private String name;
}

@JmixEntity
@Entity
class NamedByMethod {
    @Id
    private UUID id;

    @Column(name = "FIRST_NAME")
    private String firstName;

    @InstanceName
    public String getCaption() {
        return firstName;
    }
}

@JmixEntity
@MappedSuperclass
class NamedBase {
    @Id
    private UUID id;

    @InstanceName
    @Column(name = "NAME")
    private String name;
}

@JmixEntity
@Entity
class InheritsName extends NamedBase {
}

@JmixEntity
@MappedSuperclass
class UnnamedBase {
    @Id
    private UUID id;
}

@JmixEntity
class NamelessDto { // expect: JmixInstanceName
    private String value;
}
