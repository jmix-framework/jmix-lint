package io.jmix.lint.core.rules.view

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.resource.XmlDocument

/**
 * Flow UI view, fragment and main view descriptors, recognized by their root element and its namespace,
 * as Studio's `FlowUtils.isViewOrFragmentDescriptor` recognizes them.
 */
internal object ViewDescriptors {
    private val ROOTS = listOf("view", "fragment", "mainView")
    const val FRAGMENT_NAMESPACE = "http://jmix.io/schema/flowui/fragment"

    val NAMESPACES = setOf(
        "http://jmix.io/schema/flowui/view",
        FRAGMENT_NAMESPACE,
        "http://jmix.io/schema/flowui/main-view",
        "http://jmix.io/schema/tabmod/main-view",
    )

    fun of(context: LintContext): List<XmlDocument> =
        ROOTS.flatMap { context.resources.xmlDocuments(it) }.filter { it.root.namespace in NAMESPACES }
}
