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
