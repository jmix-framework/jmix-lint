package io.jmix.lint.fixtures.columnname

import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table

@JmixEntity
@Entity(name = "cn_DocumentKt")
@Table(name = "CN_DOCUMENT_KT")
open class DocumentKt {
    @Id
    @Column(name = "ID")
    var id: Long? = null

    @Column(name = "TITLE")
    var title: String? = null // expect: JmixEntityColumnName

    @Column(name = "TITLE")
    var caption: String? = null // expect: JmixEntityColumnName
}
