@file:Suppress("JmixUnusedSaveResult")

package io.jmix.lint.fixtures.suppression

import io.jmix.core.DataManager

class FileSuppressedSaveCallsKt(private val dataManager: DataManager) {
    fun save(entity: Any) {
        dataManager.save(entity) // expect-suppressed: JmixUnusedSaveResult
    }
}
