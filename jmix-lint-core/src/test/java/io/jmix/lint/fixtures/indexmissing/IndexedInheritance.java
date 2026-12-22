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

import io.jmix.core.entity.annotation.ReplaceEntity;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.util.List;

/** The root of a `JOINED` hierarchy: its table has the columns of its own attributes. */
@JmixEntity
@Entity(name = "im_Machine")
@Table(name = "IM_MACHINE", indexes = @Index(name = "IDX_IM_MACHINE_CODE", columnList = "MACHINE_CODE"))
@Inheritance(strategy = InheritanceType.JOINED)
class Machine {
    @Id
    @Column(name = "ID")
    private Long id;

    @Column(name = "MACHINE_CODE")
    private String code;

    @Column(name = "SERIAL_NUMBER")
    private String serialNumber;
}

@JmixEntity
@MappedSuperclass
class PoweredMachine extends Machine {
    @Column(name = "POWER")
    private Integer power;
}

/**
 * A `JOINED` subclass under a mapped superclass: its table has its own columns, the mapped superclass's and the
 * primary key join column, named as its parent's identifier column; not its parent's other columns.
 */
@JmixEntity
@Entity(name = "im_Drill")
@Table(name = "IM_DRILL", indexes = {
        @Index(name = "IDX_IM_DRILL_POWER", columnList = "ID, POWER, SPEED"),
        @Index(name = "IDX_IM_DRILL_CODE", columnList = "MACHINE_CODE") // expect: JmixIndexOfMissingColumn
})
class Drill extends PoweredMachine {
    @Column(name = "SPEED")
    private Integer speed;
}

/** A `JOINED` subclass that replaces its parent is stored as any other: its table doesn't have its parent's columns. */
@JmixEntity
@Entity(name = "im_ExtMachine")
@Table(name = "IM_EXT_MACHINE", indexes = {
        @Index(name = "IDX_IM_EXT_MACHINE_COLOR", columnList = "ID, COLOR"),
        @Index(name = "IDX_IM_EXT_MACHINE_SERIAL", columnList = "SERIAL_NUMBER") // expect: JmixIndexOfMissingColumn
})
@ReplaceEntity(Machine.class)
class ExtMachine extends Machine {
    @Column(name = "COLOR")
    private String color;
}

/** The root of a `SINGLE_TABLE` hierarchy: its table has its subclasses' columns too. */
@JmixEntity
@Entity(name = "im_Payment")
@Table(name = "IM_PAYMENT", indexes = {
        @Index(name = "IDX_IM_PAYMENT_CARD", columnList = "CARD_NUMBER"),
        @Index(name = "IDX_IM_PAYMENT_DTYPE", columnList = "DTYPE")
})
class Payment {
    @Id
    @Column(name = "ID")
    private Long id;
}

@JmixEntity
@Entity(name = "im_CardPayment")
class CardPayment extends Payment {
    @Column(name = "CARD_NUMBER")
    private String cardNumber;
}

/** The join column of a unidirectional one-to-many reference is in the table of the entities it refers to. */
@JmixEntity
@Entity(name = "im_Invoice")
@Table(name = "IM_INVOICE", indexes = @Index(name = "IDX_IM_INVOICE_LINES", columnList = "INVOICE_ID")) // expect: JmixIndexOfMissingColumn
class Invoice {
    @Id
    @Column(name = "ID")
    private Long id;

    @OneToMany
    @JoinColumn(name = "INVOICE_ID")
    private List<InvoiceLine> lines;
}

@JmixEntity
@Entity(name = "im_InvoiceLine")
@Table(name = "IM_INVOICE_LINE", indexes = @Index(name = "IDX_IM_INVOICE_LINE", columnList = "INVOICE_ID"))
class InvoiceLine {
    @Id
    @Column(name = "ID")
    private Long id;
}
