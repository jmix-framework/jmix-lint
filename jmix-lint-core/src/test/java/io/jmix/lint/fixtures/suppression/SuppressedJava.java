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

package io.jmix.lint.fixtures.suppression;

import io.jmix.core.DataManager;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.List;

class SuppressedSaveCalls {
    private DataManager dataManager;

    void statementComment(Object entity) {
        //noinspection JmixUnusedSaveResult
        dataManager.save(entity); // expect-suppressed: JmixUnusedSaveResult
    }

    void otherIdInComment(Object entity) {
        //noinspection JmixOther, unused
        dataManager.save(entity); // expect: JmixUnusedSaveResult
    }

    void severalIdsAndAll(Object first, Object second) {
        //noinspection unused,JmixUnusedSaveResult
        dataManager.save(first); // expect-suppressed: JmixUnusedSaveResult
        //noinspection ALL
        dataManager.save(second); // expect-suppressed: JmixUnusedSaveResult
    }

    void onlyTheInnermostStatement(Object entity, boolean flag) {
        //noinspection JmixUnusedSaveResult
        if (flag) {
            dataManager.save(entity); // expect: JmixUnusedSaveResult
        }
    }

    void commentNotRightBefore(Object entity) {
        //noinspection JmixUnusedSaveResult
        // another comment
        dataManager.save(entity); // expect: JmixUnusedSaveResult
    }

    void inLambda(List<Object> entities) {
        entities.forEach(entity -> {
            //noinspection JmixUnusedSaveResult
            dataManager.save(entity); // expect-suppressed: JmixUnusedSaveResult
        });
    }

    @SuppressWarnings("JmixUnusedSaveResult")
    void annotatedMethod(Object entity) {
        dataManager.save(entity); // expect-suppressed: JmixUnusedSaveResult
    }

    /**
     * Saves without looking at the result.
     *
     * @noinspection JmixUnusedSaveResult
     */
    void javadoc(Object entity) {
        dataManager.save(entity); // expect-suppressed: JmixUnusedSaveResult
    }
}

@SuppressWarnings({"unused", "JmixUnusedSaveResult"})
class SuppressedSaveCallsClass {
    private DataManager dataManager;

    class Inner {
        void save(Object entity) {
            dataManager.save(entity); // expect-suppressed: JmixUnusedSaveResult
        }
    }
}

@javax.annotation.processing.Generated("generator")
class GeneratedSaveCalls {
    private DataManager dataManager;

    void save(Object entity) {
        dataManager.save(entity); // expect-suppressed: JmixUnusedSaveResult
    }
}

@JmixEntity
@Entity
@Table(name = "SUPPRESSED_NO_ID")
@SuppressWarnings("JmixEntityIdMissing")
class SuppressedNoIdEntity { // expect-suppressed: JmixEntityIdMissing
    @Column(name = "NAME")
    private String name;
}

// A line comment suppresses statements only, not declarations
//noinspection JmixEntityIdMissing
@JmixEntity
@Entity
@Table(name = "COMMENTED_NO_ID")
class CommentedNoIdEntity { // expect: JmixEntityIdMissing
    @Column(name = "NAME")
    private String name;
}
