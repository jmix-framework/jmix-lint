package io.jmix.lint.fixtures.namelength;

import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.core.metamodel.annotation.Store;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Names of 64 characters are too long for the main data store's default limit of 63. The tests set the
 * limit of "legacy" to 30 and that of "archive" to 0, no limit.
 */
@JmixEntity
@Entity(name = "nl_Order")
@Table(name = "NL_ORDER_TTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTT", // expect: JmixTableNameLength
        indexes = @Index(name = "IDX_NL_ORDER_IIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIII", columnList = "CODE"), // expect: JmixIndexNameLength
        uniqueConstraints = @UniqueConstraint(name = "UK_NL_ORDER_UUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUUU", columnNames = "CODE")) // expect: JmixIndexNameLength
class LongNamesOrder {
    @Id
    @Column(name = "ID")
    private Long id;

    @Column(name = "NL_COLUMN_CCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCC")
    private String code; // expect: JmixEntityColumnName

    @Column(name = "NL_SHORT_CCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCC")
    private String note;
}

@JmixEntity
@Entity(name = "nl_Item")
@Table(name = "NL_ITEM_TTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTT", indexes = @Index(name = "IDX_NL_ITEM_IIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIIII", columnList = "ID"))
class FittingNamesItem {
    @Id
    @Column(name = "ID")
    private Long id;
}

@JmixEntity
@Store(name = "legacy")
@Entity(name = "nl_Legacy")
@Table(name = "NL_LEGACY_LLLLLLLLLLLLLLLLLLLLL") // expect: JmixTableNameLength
class LegacyEntity {
    @Id
    @Column(name = "ID")
    private Long id;
}

@JmixEntity
@Store(name = "archive")
@Entity(name = "nl_Archive")
@Table(name = "NL_ARCHIVE_AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA")
class ArchiveEntity {
    @Id
    @Column(name = "ID")
    private Long id;
}
