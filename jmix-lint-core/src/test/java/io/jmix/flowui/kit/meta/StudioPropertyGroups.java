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

package io.jmix.flowui.kit.meta;

/** Stub of the property groups of jmix-flowui-kit 3.x: interfaces that extend one another. */
public interface StudioPropertyGroups {

    @StudioPropertyGroup(properties = @StudioProperty(xmlAttribute = "id"))
    interface BaseComponent {
    }

    @StudioPropertyGroup(properties = @StudioProperty(xmlAttribute = "class", useAsInjectionType = true))
    interface FragmentComponent extends BaseComponent {
    }
}
