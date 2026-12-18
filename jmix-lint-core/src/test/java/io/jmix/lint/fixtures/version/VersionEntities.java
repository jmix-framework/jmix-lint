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

package io.jmix.lint.fixtures.version;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;

import java.util.UUID;

@JmixEntity
@Entity
class TwoVersions {
    @Id
    private UUID id;

    @Version
    @Column(name = "VERSION")
    private Integer version;

    @Version
    @Column(name = "SECOND_VERSION")
    private Integer secondVersion; // expect: JmixDuplicatedVersionAnnotation
}

@JmixEntity
@MappedSuperclass
class VersionedBase {
    @Id
    private UUID id;

    @Version
    @Column(name = "VERSION")
    private Integer version;
}

@JmixEntity
@Entity
class VersionedChild extends VersionedBase {
    @Version
    @Column(name = "OWN_VERSION")
    private Integer ownVersion; // expect: JmixDuplicatedVersionAnnotation
}

@JmixEntity
@Entity
class InheritsVersion extends VersionedBase {
    @Column(name = "NAME")
    private String name;
}
