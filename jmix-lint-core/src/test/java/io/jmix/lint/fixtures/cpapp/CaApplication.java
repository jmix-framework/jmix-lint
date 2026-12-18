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

package io.jmix.lint.fixtures.cpapp;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The module the classpath rules check. Its classpath holds the cpmodule and cpweb classes as other modules of the
 * build (cpweb is an application module) and the cplib classes as an add-on jar.
 */
@SpringBootApplication
public class CaApplication {
}
