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

package io.jmix.lint.fixtures.cpapp;

import io.jmix.core.entity.annotation.ReplaceEntity;
import io.jmix.core.metamodel.annotation.DatatypeDef;
import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.PropertyDatatype;
import io.jmix.core.metamodel.annotation.Store;
import io.jmix.flowui.view.template.ListViewTemplate;
import io.jmix.lint.fixtures.cplib.ClProduct;
import io.jmix.lint.fixtures.cpmodule.CmOrder;
import io.jmix.lint.fixtures.cpweb.CwSession;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

// The name and the table of an entity of another module of the build
@JmixEntity
@Entity(name = "cpm_Order") // expect: JmixUniqueEntityName
@Table(name = "CPM_ORDER") // expect: JmixUniqueTableName
class CaOrder {
    @Id
    UUID id;
}

// The name and the table of an add-on entity
@JmixEntity(name = "cpl_Product") // expect: JmixUniqueEntityName
@Entity(name = "ca_Product")
@Table(name = "CPL_PRODUCT") // expect: JmixUniqueTableName
class CaProduct {
    @Id
    UUID id;
}

// The same name in both annotations counts once; a template view with its menu item
@JmixEntity(name = "ca_Invoice")
@Entity(name = "ca_Invoice")
@Table(name = "CA_INVOICE")
@ListViewTemplate(parentMenu = "ca_reports")
class CaInvoice {
    @Id
    UUID id;
}

// Tables of one data store
@JmixEntity
@Entity(name = "ca_FirstArchive")
@Table(name = "CA_ARCHIVE") // expect: JmixUniqueTableName
class CaFirstArchive {
    @Id
    UUID id;
}

@JmixEntity
@Entity(name = "ca_SecondArchive")
@Table(name = "CA_ARCHIVE") // expect: JmixUniqueTableName
class CaSecondArchive {
    @Id
    UUID id;
}

@JmixEntity
@Store(name = "archive")
@Entity(name = "ca_StoredArchive")
@Table(name = "CA_ARCHIVE")
class CaStoredArchive {
    @Id
    UUID id;
}

// A table named after the entity, as JPA names it without @Table
@JmixEntity
@Entity(name = "CA_DERIVED")
class CaDerived {
    @Id
    UUID id;
}

@JmixEntity
@Entity(name = "ca_Tabled")
@Table(name = "CA_DERIVED") // expect: JmixUniqueTableName
class CaTabled {
    @Id
    UUID id;
}

// Names that aren't quoted are compared ignoring case; quoted ones with their spelling
@JmixEntity
@Entity(name = "ca_LowerOrder")
@Table(name = "cpm_order") // expect: JmixUniqueTableName
class CaLowerOrder {
    @Id
    UUID id;
}

@JmixEntity
@Entity(name = "ca_QuotedNote")
@Table(name = "\"CA_NOTE\"")
class CaQuotedNote {
    @Id
    UUID id;
}

@JmixEntity
@Entity(name = "ca_LowerQuotedNote")
@Table(name = "\"ca_note\"")
class CaLowerQuotedNote {
    @Id
    UUID id;
}

// An entity isn't compared with its parents and children
@JmixEntity
@Entity(name = "ca_Shipment")
@Table(name = "CA_SHIPMENT")
class CaShipment {
    @Id
    UUID id;
}

@JmixEntity
@Entity(name = "ca_ExtShipment")
@Table(name = "CA_SHIPMENT")
class CaExtShipment extends CaShipment {
}

// Replaced entities: of this application module and of another application module are reported; of a module
// without an application class and of an add-on aren't
@JmixEntity
@Entity
@ReplaceEntity(CaInvoice.class) // expect: JmixReplaceEntityInSameProject
class CaExtInvoice extends CaInvoice {
}

@JmixEntity
@Entity
@ReplaceEntity(CwSession.class) // expect: JmixReplaceEntityInSameProject
class CaExtSession extends CwSession {
}

@JmixEntity
@Entity
@ReplaceEntity(CmOrder.class)
class CaExtOrder extends CmOrder {
}

@JmixEntity
@Entity
@ReplaceEntity(ClProduct.class)
class CaExtProduct extends ClProduct {
}

// Datatypes of an add-on and of the module; an empty id means none
@DatatypeDef(id = "ca_percent", javaClass = BigDecimal.class)
class CaPercentDatatype {
}

@JmixEntity
class CaPayment {
    @PropertyDatatype("cpl_money")
    BigDecimal amount;

    @PropertyDatatype("ca_percent")
    BigDecimal rate;

    @PropertyDatatype("ca_unknown") // expect: JmixUnknownPropertyDatatype
    BigDecimal fee;

    @PropertyDatatype("")
    String note;
}
