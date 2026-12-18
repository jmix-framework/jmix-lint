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

package io.jmix.flowui.xml.layout.support;

/** Test stub with the same name as the real type: since Jmix 2.3 it reads the provided attribute of data components. */
public class DataComponentsLoaderSupport {

    protected boolean checkProvided(boolean provided, Object hostDataHolder) {
        if (provided && hostDataHolder == null) {
            throw new IllegalStateException("Host data holder is null");
        }
        return provided;
    }
}
