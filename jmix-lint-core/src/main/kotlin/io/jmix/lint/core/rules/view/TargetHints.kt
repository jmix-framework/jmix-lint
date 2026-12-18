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

package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Hints

/** Hints for an id that a view or fragment descriptor doesn't have ([io.jmix.lint.core.Finding.hint]). */
internal object TargetHints {

    /** What an id names, by the target of `@Subscribe` or `@Install`, or by the class of an injected field. */
    enum class Kind(val what: String, val elements: String) {
        COMPONENT("component ids", "components with ids"),
        DATA_CONTAINER("data container ids", "data containers"),
        DATA_LOADER("data loader ids", "data loaders"),
    }

    fun kind(target: String): Kind = when (target) {
        "DATA_CONTAINER" -> Kind.DATA_CONTAINER
        "DATA_LOADER" -> Kind.DATA_LOADER
        else -> Kind.COMPONENT
    }

    /**
     * The ids that [id] could have been, in the descriptor of [scope] and those it extends. For a path such as
     * `dataGrid.missing`, the names of the component's parts ([ViewControllers.partNames]) if it is found, else
     * the component ids.
     */
    fun missingId(controllers: ViewControllers, scope: DescriptorScope, id: String, kind: Kind): String? {
        if (kind == Kind.COMPONENT && '.' in id) {
            val componentId = id.substringBefore('.')
            val component = scope.byId(componentId) ?: return idHint(scope, componentId, kind)
            val part = id.substringAfter('.').removeSurrounding("[", "]")
            return Hints.alternatives(part, controllers.partNames(scope, component), "parts of `$componentId`")
                ?: "`$componentId` has no actions, columns or components with ids."
        }
        return idHint(scope, id, kind)
    }

    private fun idHint(scope: DescriptorScope, id: String, kind: Kind): String =
        Hints.alternatives(id, ids(scope, kind), kind.what) ?: "The descriptor has no ${kind.elements}."

    /** The ids of [kind]: of data containers or loaders inside `data`, else of the elements outside it. */
    private fun ids(scope: DescriptorScope, kind: Kind): List<String> {
        val data = scope.dataElements().flatMap { it.descendants().toList() }
        val elements = when (kind) {
            Kind.DATA_CONTAINER -> data.filter { it.name in CONTAINERS }
            Kind.DATA_LOADER -> data.filter { it.name == LOADER }
            Kind.COMPONENT -> {
                val dataIds = data.mapNotNull { it.attribute(DescriptorElements.ID) }.toSet()
                return scope.all().mapNotNull { it.attribute(DescriptorElements.ID) }.filter { it !in dataIds }.toList()
            }
        }
        return elements.mapNotNull { it.attribute(DescriptorElements.ID) }
    }

    private const val LOADER = "loader"
    private val CONTAINERS = setOf("instance", "collection", "keyValueInstance", "keyValueCollection")
}
