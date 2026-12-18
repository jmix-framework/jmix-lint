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

package io.jmix.flowui.component.propertyfilter;

/**
 * Test stub with the same name as the real type: the operations of Jmix 2.7 and later, and the check of the operation
 * that Jmix 3.0 adds to {@code setOperation}.
 */
public class PropertyFilter<V> {

    public void setOperation(Operation operation) {
        throw new IllegalArgumentException(String.format("Operation '%s' is not available for property '%s'",
                operation.name(), "property"));
    }

    public enum Operation {
        EQUAL, NOT_EQUAL, GREATER, GREATER_OR_EQUAL, LESS, LESS_OR_EQUAL, CONTAINS, NOT_CONTAINS, STARTS_WITH,
        ENDS_WITH, IS_SET, IN_LIST, NOT_IN_LIST, IN_INTERVAL, DATE_EQUALS, IS_COLLECTION_EMPTY,
        MEMBER_OF_COLLECTION, NOT_MEMBER_OF_COLLECTION
    }
}
