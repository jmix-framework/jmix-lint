package io.jmix.lint.core.rules.view

import io.jmix.lint.core.Finding
import io.jmix.lint.core.LintContext
import io.jmix.lint.core.Rule
import io.jmix.lint.core.RuleInfo
import io.jmix.lint.core.Severity
import io.jmix.lint.core.finding

/**
 * Port of Studio's `ProvidedAttributeForFragmentInspection`: `provided="true"` on a data container or loader
 * in a view or main view descriptor. Only a fragment's data components can be provided by its host;
 * elsewhere Jmix fails with "Host data holder is null" (`DataComponentsLoaderSupport.checkProvided`, which
 * reads the value with `Boolean.parseBoolean`). Studio checks loaders too, only UI descriptors and only the
 * value `true` as changed on its `feature/jmix-lint` branch.
 */
class ProvidedAttributeRule : Rule {

    override val info = RuleInfo(
        id = "JmixProvidedAttributeForFragmentInspection",
        name = "Incorrect \"provided\" attribute of data containers and loaders",
        description = "Reports provided=\"true\" on a data container or loader in a Flow UI view or main " +
            "view descriptor: only a fragment's data components can be provided.",
        defaultSeverity = Severity.ERROR,
    )

    override fun check(context: LintContext): List<Finding> =
        ViewDescriptors.of(context)
            .filter { it.root.namespace != ViewDescriptors.FRAGMENT_NAMESPACE }
            .flatMap { document ->
                DescriptorElements.all(document)
                    .filter { it.name in DATA_COMPONENTS && it.attribute(PROVIDED).toBoolean() }
                    .map { element ->
                        finding(
                            "Attribute 'provided' makes sense for Fragments only",
                            context.locate(document.file, element, PROVIDED),
                            "${document.file.resourcePath}#${element.attribute(DescriptorElements.ID) ?: element.name}@${element.line}",
                        )
                    }
                    .toList()
            }

    private companion object {
        const val PROVIDED = "provided"
        val DATA_COMPONENTS = setOf("instance", "collection", "keyValueCollection", "keyValueInstance", "loader")
    }
}
