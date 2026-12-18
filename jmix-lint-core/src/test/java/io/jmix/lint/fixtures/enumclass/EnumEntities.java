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

package io.jmix.lint.fixtures.enumclass;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

import java.util.UUID;

enum PlainColor {
    RED
}

@JmixEntity
@Entity
class EnumOrder {
    @Id
    private UUID id;

    @Column(name = "STATUS")
    private OrderStatus status; // expect: JmixDeclaringEnumClass

    @Column(name = "STATUS_ID")
    private String statusId;

    @Enumerated(EnumType.STRING)
    @Column(name = "COLOR")
    private PlainColor color;
}
