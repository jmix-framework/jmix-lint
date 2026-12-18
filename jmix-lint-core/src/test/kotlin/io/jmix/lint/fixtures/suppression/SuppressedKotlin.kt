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
