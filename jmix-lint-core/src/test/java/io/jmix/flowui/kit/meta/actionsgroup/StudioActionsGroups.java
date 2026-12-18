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

package io.jmix.flowui.kit.meta.actionsgroup;

import io.jmix.flowui.kit.meta.StudioActionsGroup;
import io.jmix.flowui.kit.meta.StudioUiKit;

/** Stub of the action groups of jmix-flowui-kit. */
@StudioUiKit
public interface StudioActionsGroups {

    @StudioActionsGroup(
            actionClassFqn = "io.jmix.flowui.action.view.ViewAction",
            target = {"io.jmix.flowui.view.View"})
    void viewActions();

    @StudioActionsGroup(
            actionClassFqn = "io.jmix.flowui.action.list.ListDataComponentAction",
            target = {"io.jmix.flowui.component.ListDataComponent"})
    void listDataComponentActions();
}
