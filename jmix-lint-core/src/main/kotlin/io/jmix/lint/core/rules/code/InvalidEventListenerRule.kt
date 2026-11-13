package io.jmix.lint.core.rules.code

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Spring
import io.jmix.lint.core.jmix.isViewOrFragment

class InvalidEventListenerRule : Rule {

    override val info = RuleInfo(
        id = "JmixInvalidEventListener",
        name = "Invalid event listener",
        description = "Reports @EventListener and @TransactionalEventListener methods of Spring beans that are " +
            "final, as Kotlin methods are by default. If the bean is proxied (@Transactional, @Authenticated and " +
            "so on), the call runs on the proxy, whose injected fields are null.",
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            // Jmix calls the @EventListener methods of views and fragments on the instance itself, never on a
            // proxy (EventListenerDependencyInjector), so final does no harm there.
            .filter { !classes.isViewOrFragment(it) }
            .flatMap { it.methods }
            .filter { it.isFinal }
            .mapNotNull { method ->
                val annotation = method.annotation(Spring.EVENT_LISTENER, Spring.TRANSACTIONAL_EVENT_LISTENER)
                    ?: return@mapNotNull null
                finding(
                    "@${annotation.shortName} method should not be final to avoid runtime problems with injection",
                    context.locate(method),
                    method.displayName,
                )
            }
    }
}
