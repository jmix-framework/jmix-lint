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

package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding
import io.jmix.lint.core.jmix.FlowUiFeature

/**
 * Port of Studio's `ProvidedAttributeForFragmentInspection`: `provided="true"` on a data container or loader
 * in a view or main view descriptor. Only a fragment's data components can be provided by its host;
 * elsewhere Jmix fails with "Host data holder is null" (`DataComponentsLoaderSupport.checkProvided`, which
 * reads the value with `Boolean.parseBoolean`). Studio checks loaders too, only UI descriptors and only the
 * value `true` as changed on its `feature/jmix-lint` branch.
 *
 * Before Jmix 2.3, which has no fragments, Jmix doesn't read the attribute: an `INFO` then
 * ([FlowUiFeature.PROVIDED_DATA_COMPONENTS]).
 */
class ProvidedAttributeRule : Rule {

    override val info = RuleInfo(
        id = "JmixProvidedAttributeForFragmentInspection",
        name = "Incorrect \"provided\" attribute of data containers and loaders",
        description = "Reports provided=\"true\" on a data container or loader in a Flow UI view or main " +
            "view descriptor: only a fragment's data components can be provided.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> {
        val read = FlowUiFeature.PROVIDED_DATA_COMPONENTS.isIn(context)
        return ViewDescriptors.of(context)
            .filter { it.root.namespace != ViewDescriptors.FRAGMENT_NAMESPACE }
            .flatMap { document ->
                DescriptorElements.all(document)
                    .filter { it.name in DATA_COMPONENTS && it.attribute(PROVIDED).toBoolean() }
                    .map { element ->
                        finding(
                            "Attribute 'provided' makes sense for Fragments only",
                            context.locate(document.file, element, PROVIDED),
                            "${document.file.resourcePath}#${element.attribute(DescriptorElements.ID) ?: element.name}@${element.line}",
                            if (read) info.defaultSeverity else Severity.INFO,
                            if (read) null else IGNORED,
                        )
                    }
                    .toList()
            }
    }

    private companion object {
        const val PROVIDED = "provided"
        val IGNORED = "This Jmix doesn't read `provided`: Jmix ${FlowUiFeature.PROVIDED_DATA_COMPONENTS.since} added it, with fragments."
        val DATA_COMPONENTS = setOf("instance", "collection", "keyValueCollection", "keyValueInstance", "loader")
    }
}
