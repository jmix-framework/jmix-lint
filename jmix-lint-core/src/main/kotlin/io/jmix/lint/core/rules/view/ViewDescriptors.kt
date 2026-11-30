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

    /**
     * Namespaces of the descriptor elements Studio's descriptor inspection checks: those of descriptors and of the
     * add-on components (`FlowNameSpaces.descriptorNamespaces`).
     */
    val ELEMENT_NAMESPACES = NAMESPACES + setOf(
        "http://jmix.io/schema/charts/ui",
        "http://jmix.io/schema/maps/ui",
        "http://jmix.io/schema/search/ui",
        "http://jmix.io/schema/kanban/ui",
        "http://jmix.io/schema/webdav/ui",
        "http://jmix.io/schema/groupgrid/ui",
        "http://jmix.io/schema/superset/ui",
        "http://jmix.io/schema/pvttbl/ui",
        "http://jmix.io/schema/notifications/ui",
        "http://jmix.io/schema/vaadin-commercial-components/ui",
        "http://jmix.io/schema/vaadin-board/ui",
        "http://jmix.io/schema/vaadin-dashboard/ui",
        "http://jmix.io/schema/vaadin-spreadsheet/ui",
    )

    fun of(context: LintContext): List<XmlDocument> =
        ROOTS.flatMap { context.resources.xmlDocuments(it) }.filter { it.root.namespace in NAMESPACES }
}
