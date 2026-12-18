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

package io.jmix.lint.fixtures.savecall

import io.jmix.core.DataManager

class SaveCallsKt(private val dataManager: DataManager) {

    fun discarded(entity: Any) {
        dataManager.save(entity) // expect: JmixUnusedSaveResult
    }

    fun returned(entity: Any): Any = dataManager.save(entity)

    fun assigned(entity: Any): String {
        val saved: Any = dataManager.save(entity)
        return saved.toString()
    }

    fun inForEach(entities: List<Any>) {
        entities.forEach { dataManager.save(it) } // expect: JmixUnusedSaveResult
    }

    fun inFinally(entity: Any) {
        try {
            entity.toString()
        } finally {
            dataManager.save(entity) // expect: JmixUnusedSaveResult
        }
    }

    fun inLambda(): (Any) -> Any = { dataManager.save(it) }
}
