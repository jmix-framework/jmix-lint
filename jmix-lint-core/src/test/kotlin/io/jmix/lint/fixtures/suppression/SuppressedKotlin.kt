package io.jmix.lint.fixtures.suppression

import io.jmix.core.DataManager
import io.jmix.core.metamodel.annotation.JmixEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table

class SuppressedSaveCallsKt(private val dataManager: DataManager) {

    @Suppress("JmixUnusedSaveResult")
    fun annotated(entity: Any) {
        dataManager.save(entity) // expect-suppressed: JmixUnusedSaveResult
    }

    @Suppress("unused", "jmixunusedsaveresult")
    fun ignoringCase(entity: Any) {
        dataManager.save(entity) // expect-suppressed: JmixUnusedSaveResult
    }

    fun lineCommentIsNotRead(entity: Any) {
        //noinspection JmixUnusedSaveResult
        dataManager.save(entity) // expect: JmixUnusedSaveResult
    }

    @Suppress("ALL")
    fun noAllInKotlin(entity: Any) {
        dataManager.save(entity) // expect: JmixUnusedSaveResult
    }
}

@Suppress("JmixUnusedSaveResult")
class SuppressedSaveCallsClassKt(private val dataManager: DataManager) {
    fun save(entity: Any) {
        dataManager.save(entity) // expect-suppressed: JmixUnusedSaveResult
    }
}

@JmixEntity
@Entity
@Table(name = "SUPPRESSED_NO_ID_KT")
@Suppress("JmixEntityIdMissing")
open class SuppressedNoIdEntityKt { // expect-suppressed: JmixEntityIdMissing
    @Column(name = "NAME")
    var name: String? = null
}
