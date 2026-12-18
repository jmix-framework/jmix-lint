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

package io.jmix.lint.fixtures.locations;

import java.util.ArrayList;
import java.util.List;

/**
 * The class LocatedJava is mentioned here before its declaration,
 * and so is the field String comment, in the Javadoc.
 */
@SuppressWarnings("unused")
public class LocatedJava {

    public LocatedJava(String comment, int count) {
        this.comment = comment;
    }

    private String note, comment;

    public void save(String value) {
        List<String> list = new ArrayList<>();
        list.add(value);
    }

    public void save(String value, int count) {
        // save(value) in a comment
    }

    public static class Inner {
        void run() {
        }
    }
}
