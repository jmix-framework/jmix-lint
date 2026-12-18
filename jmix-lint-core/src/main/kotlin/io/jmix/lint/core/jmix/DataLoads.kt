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

package io.jmix.lint.core.jmix

import io.jmix.lint.core.bytecode.MethodCall
import io.jmix.lint.core.bytecode.ProjectClasses

/**
 * A call that loads data, as Studio's `DataLoadCallInspection.isDataLoadCall` recognizes it: a `load...` method
 * of `DataManager` or `UnconstrainedDataManager`, or a method of a `JmixDataRepository` that doesn't write
 * (`save...`, `delete...`, `remove...`, `flush...`), isn't one of `Object`'s, and isn't `create()`, which
 * instantiates an entity, or `getDataManager()`. The class a call names is the type of the object it is made on.
 */
fun ProjectClasses.isDataLoadCall(call: MethodCall): Boolean {
    if (call.name.startsWith("<")) return false
    val owner = find(call.ownerName) ?: return false
    if (isSubtype(owner, Jmix.DATA_MANAGER) || isSubtype(owner, Jmix.UNCONSTRAINED_DATA_MANAGER)) {
        return call.name.startsWith("load")
    }
    if (isSubtype(owner, Jmix.JMIX_DATA_REPOSITORY)) {
        return call.name !in OBJECT_METHODS && call.name !in REPOSITORY_NON_LOADING_METHODS &&
            REPOSITORY_WRITE_PREFIXES.none { call.name.startsWith(it) }
    }
    return false
}

private val REPOSITORY_WRITE_PREFIXES = listOf("save", "delete", "remove", "flush")

private val REPOSITORY_NON_LOADING_METHODS = setOf("create", "getDataManager")

private val OBJECT_METHODS = setOf("equals", "hashCode", "toString", "getClass", "notify", "notifyAll", "wait", "clone", "finalize")
