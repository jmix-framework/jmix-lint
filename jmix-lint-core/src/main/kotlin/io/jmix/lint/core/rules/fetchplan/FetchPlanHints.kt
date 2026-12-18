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

package io.jmix.lint.core.rules.fetchplan

/** Hints of findings about a path that a data container's fetch plan doesn't load. */
internal object FetchPlanHints {

    /**
     * Which fetch plan to add [path] to: the container's inline one, or the one its `fetchPlan` attribute names. A
     * built-in one (`_base`, `_local`, `_instance_name`) can't be changed, and one of an add-on or of another module
     * isn't the module's to change: an inline one that extends it takes its place.
     */
    fun addTo(path: List<String>, fetchPlan: EntityFetchPlans.FetchPlan, containerId: String?, inline: Boolean): String {
        val property = "`${path.joinToString(".")}`"
        return when {
            inline -> "Add $property to the inline `fetchPlan` of the data container `$containerId`."
            fetchPlan.builtIn ->
                "`${fetchPlan.name}` is a built-in fetch plan: give the data container `$containerId` an inline " +
                    "`<fetchPlan extends=\"${fetchPlan.name}\">` with $property instead of the `fetchPlan` attribute."
            fetchPlan.library ->
                "`${fetchPlan.name}` is a fetch plan of an add-on or of another module: give the data container " +
                    "`$containerId` an inline `<fetchPlan extends=\"${fetchPlan.name}\">` with $property instead of the " +
                    "`fetchPlan` attribute."
            else -> "Add $property to the fetch plan `${fetchPlan.name}` of the data container `$containerId`."
        }
    }
}
