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

package com.example.actions;

import io.jmix.flowui.action.ActionType;
import io.jmix.flowui.kit.action.BaseAction;

/** An abstract base of an action of the application, with the type of its subclass: Jmix doesn't register it. */
@ActionType("app_report")
public abstract class ReportBaseAction extends BaseAction {
}
