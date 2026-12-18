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

package io.jmix.lint.core.rules

import io.jmix.lint.core.rules.RuleFixtures.assertMatchesExpectations
import io.jmix.lint.core.rules.code.UnusedSaveResultRule
import io.jmix.lint.core.rules.entity.EntityIdMissingRule
import io.jmix.lint.core.rules.fetchplan.FetchPlanClassAttributeRule
import io.jmix.lint.core.rules.fetchplan.FetchPlanNameAttributeRule
import io.jmix.lint.core.rules.menu.DuplicatedMenuItemRule
import io.jmix.lint.core.rules.menu.MenuItemIconRule
import org.junit.jupiter.api.Test

/** Findings suppressed the way IntelliJ IDEA suppresses inspections; see the `suppression` fixtures. */
class SuppressionRulesTest {

    @Test
    fun `statements and declarations in Java and Kotlin`() {
        assertMatchesExpectations(UnusedSaveResultRule(), "suppression")
    }

    @Test
    fun `classes in Java and Kotlin`() {
        assertMatchesExpectations(EntityIdMissingRule(), "suppression")
    }

    @Test
    fun `XML elements, not their descendants`() {
        assertMatchesExpectations(DuplicatedMenuItemRule(), "suppression")
        assertMatchesExpectations(MenuItemIconRule(), "suppression")
    }

    @Test
    fun `XML files, for the suppressed rule only`() {
        assertMatchesExpectations(FetchPlanClassAttributeRule(), "suppression")
        assertMatchesExpectations(FetchPlanNameAttributeRule(), "suppression")
    }
}
