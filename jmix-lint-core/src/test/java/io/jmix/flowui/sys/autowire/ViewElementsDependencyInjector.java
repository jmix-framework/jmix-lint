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

package io.jmix.flowui.sys.autowire;

import io.jmix.flowui.view.MessageBundle;

/**
 * Test stub with the same name as the real type. Since Jmix 2.3 it injects a {@link MessageBundle} into a field
 * annotated with {@code @ViewComponent}; the rules tell that version by the reference.
 */
public class ViewElementsDependencyInjector {

    protected MessageBundle createMessageBundle() {
        return new MessageBundle();
    }
}
