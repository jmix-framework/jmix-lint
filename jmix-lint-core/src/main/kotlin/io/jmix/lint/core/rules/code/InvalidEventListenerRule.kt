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

package io.jmix.lint.core.rules.code

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.Spring
import io.jmix.lint.core.jmix.isViewOrFragment

class InvalidEventListenerRule : Rule {

    override val info = RuleInfo(
        id = "JmixInvalidEventListener",
        name = "Invalid event listener",
        description = "Reports @EventListener and @TransactionalEventListener methods that are final, as Kotlin " +
            "methods are by default, in Spring beans whose class isn't. If the bean is proxied (@Transactional, " +
            "@Authenticated and so on), the call runs on the proxy, whose injected fields are null.",
        defaultSeverity = Severity.WARNING,
    )

    override fun check(context: LintContext): List<Finding> {
        val classes = context.classes
        return classes.projectClasses
            // Spring can't proxy a final class by subclassing it: it calls the method on the bean itself, or
            // fails at startup if the bean needs such a proxy. Either way, final methods do no harm there.
            .filter { !it.isFinal }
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
