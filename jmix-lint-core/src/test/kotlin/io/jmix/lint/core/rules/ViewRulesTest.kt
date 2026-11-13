package io.jmix.lint.core.rules

import io.jmix.lint.core.rules.RuleFixtures.assertMatchesExpectations
import io.jmix.lint.core.rules.view.IncorrectCreateUiComponentRule
import io.jmix.lint.core.rules.view.ThemeUtilityClassesRule
import io.jmix.lint.core.rules.view.TransactionalAnnotationUsageRule
import io.jmix.lint.core.rules.view.ViewControllerRouteRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ViewRulesTest {

    @Test
    fun `transactional in views and fragments`() {
        assertMatchesExpectations(TransactionalAnnotationUsageRule(), "views")
    }

    @Test
    fun `duplicated route`() {
        val messages = assertMatchesExpectations(ViewControllerRouteRule(), "views")
            .associate { it.target to it.message }

        assertEquals(
            "Duplicated @Route value \"orders\". See io.jmix.lint.fixtures.views.OrderListView",
            messages["io.jmix.lint.fixtures.views.OrderCopyView"],
        )
    }

    @Test
    fun `UI component created with its constructor`() {
        assertMatchesExpectations(IncorrectCreateUiComponentRule(), "views")
    }

    @Test
    fun `non-constant field in theme utility classes`() {
        assertMatchesExpectations(ThemeUtilityClassesRule(), "views")
    }
}
