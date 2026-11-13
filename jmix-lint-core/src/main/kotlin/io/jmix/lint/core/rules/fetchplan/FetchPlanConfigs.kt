package io.jmix.lint.core.rules.fetchplan

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement

/**
 * Fetch plan configuration files (`fetch-plans.xml`), recognized by their root element. Studio only checks
 * the files listed in `jmix.core.fetch-plans-config`; other `<fetchPlans>` files aren't loaded at runtime.
 */
internal object FetchPlanConfigs {
    const val ROOT = "fetchPlans"
    const val FETCH_PLAN = "fetchPlan"
    const val PROPERTY = "property"
    const val NAME = "name"
    const val CLASS = "class"
    const val ENTITY = "entity"

    fun of(context: LintContext): List<XmlDocument> = context.resources.xmlDocuments(ROOT)

    /** All `<fetchPlan>` elements of the file. */
    fun fetchPlans(document: XmlDocument): List<XmlElement> =
        (sequenceOf(document.root) + document.root.descendants()).filter { it.name == FETCH_PLAN }.toList()
}
