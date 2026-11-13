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
