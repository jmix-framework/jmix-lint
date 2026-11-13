package io.jmix.lint.fixtures.savecall;

import io.jmix.core.DataManager;
import io.jmix.core.SaveContext;
import io.jmix.core.UnconstrainedDataManager;

import java.util.List;
import java.util.function.Function;

class SaveCalls {
    private DataManager dataManager;
    private UnconstrainedDataManager unconstrainedDataManager;

    void discarded(Object entity) {
        dataManager.save(entity); // expect: JmixUnusedSaveResult
    }

    Object assigned(Object entity) {
        Object saved = dataManager.save(entity);
        return saved;
    }

    Object returned(Object entity) {
        return dataManager.save(entity);
    }

    String chained(Object entity) {
        return dataManager.save(entity).toString();
    }

    void saveContext(SaveContext saveContext) {
        dataManager.save(saveContext);
    }

    void several(Object first, Object second) {
        dataManager.save(first, second); // expect: JmixUnusedSaveResult
    }

    void unconstrained(Object entity) {
        unconstrainedDataManager.save(entity); // expect: JmixUnusedSaveResult
    }

    void inConsumer(List<Object> entities) {
        entities.forEach(entity -> dataManager.save(entity)); // expect: JmixUnusedSaveResult
    }

    // javac copies the finally block into every path that leaves the try block
    void inFinally(Object entity) {
        try {
            entity.toString();
        } finally {
            dataManager.save(entity); // expect: JmixUnusedSaveResult
        }
    }

    Function<Object, Object> inFunction() {
        return entity -> dataManager.save(entity);
    }

    void otherSave(Repository repository, Object entity) {
        repository.save(entity);
    }

    interface Repository {
        Object save(Object entity);
    }
}
