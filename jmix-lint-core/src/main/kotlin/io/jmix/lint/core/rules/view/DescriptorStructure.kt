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

import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.ProjectClasses
import io.jmix.lint.core.resource.XmlElement
import io.jmix.lint.core.rules.view.ComponentLibrary.Description
import io.jmix.lint.core.rules.view.ComponentLibrary.Kind

/**
 * The children a component, element, facet or data component of a Flow UI descriptor may have, by the component
 * library ([ComponentLibrary]), as Studio's `FlowViewDescriptorInspection.checkSubTags` checks them:
 *
 * - an icon element (`icon`, `clearButtonIcon`, `uploadIcon` and others) has one child, unless it has an `icon`
 *   attribute (an `uploadIcon` has one child whatever its attributes);
 * - no more children than `availableChildren.totalChildrenCount`;
 * - a child that is one of the component's elements, element groups or its actions group appears only once if
 *   that is limited: an actions group, a group, or an element with `unlimitedCount = false`; so does an element of
 *   an element group;
 * - the other children, the components, are counted by their tag against each `availableTags` entry, or all
 *   together for `ANY_TAG`, and by their class against each `availableClasses` entry, or all together for
 *   `ANY_CLASS`, with `enableInspection`; with no `availableTags`, a component of none of the classes can't be a
 *   child. A component whose class isn't known isn't counted by class.
 *
 * Only the first count that is exceeded is reported, as in Studio. Studio's `feature/jmix-lint` branch and
 * jmix-lint differ from its releases (2026-12-04): a child that can't be a child is reported whether or not a count
 * is exceeded (the releases stop at the first count exceeded); an `availableTags` entry with a namespace alias
 * (`alias:name`) counts the components of that local name, as Jmix finds a component by its local name (the releases
 * compare the whole entry with the local name, which never matches); and the elements of a group are checked (the
 * releases check those of a component, element, facet or data component only).
 */
internal class DescriptorStructure(private val library: ComponentLibrary, private val classes: ProjectClasses) {

    /** The problems with the element's children: the element, or child, to report and the message. */
    fun problems(element: XmlElement): List<Pair<XmlElement, String>> {
        val description = library.describe(element) ?: return emptyList()
        val name = "<${element.name}>"
        if (description.kind == Kind.ELEMENT && description.xmlElement in ICON_ELEMENTS) {
            if (element.children.size != 1 && (!element.hasAttribute(ICON) || element.name == UPLOAD_ICON)) {
                return listOf(element to "$name tag should have exactly one subtag")
            }
        }
        if (description.kind == Kind.ELEMENTS_GROUP) return limitedMembers(element, element.children, library.groupMembers(description))
        if (!description.isContainer) return emptyList()
        val children = element.children
        val available = description.availableChildren
        if (children.size > available.totalChildrenCount) {
            return listOf(element to "$name can not have more than ${available.totalChildrenCount} sub tag(s)")
        }
        val members = library.elementsAndGroups(description)
        val (components, elementTags) = children.partition { child -> members.none { it.hasEquivalentTag(child) } }
        val problems = limitedMembers(element, elementTags, members).toMutableList()
        if (available.isEmpty) return problems

        // The other children, by their tags and their classes
        var countExceeded = false
        fun exceeded(maxCount: Long, what: String) {
            problems += element to if (maxCount == 0L) "$name can not have sub tags" else "$name can not have more than $maxCount $what"
            countExceeded = true
        }
        for (info in available.tags.filter { it.enableInspection }) {
            if (countExceeded) break
            if (info.qualifiedName == ANY_TAG) {
                if (components.size > info.maxCount) exceeded(info.maxCount, "child tags")
            } else if (components.count { hasName(it, info.qualifiedName) } > info.maxCount) {
                exceeded(info.maxCount, "<${info.qualifiedName}>")
            }
        }
        val unsupported = LinkedHashSet<XmlElement>()
        val supported = HashSet<XmlElement>()
        for (info in available.classes.filter { it.enableInspection }) {
            if (info.qualifiedName == ANY_CLASS) {
                supported += components
                if (!countExceeded && components.size > info.maxCount) exceeded(info.maxCount, "child tags")
                continue
            }
            val suitable = components.filter { child ->
                val childClass = childClass(child) ?: return@filter false
                isA(childClass, info.qualifiedName).also { if (!it) unsupported += child }
            }
            supported += suitable
            if (!countExceeded && suitable.size > info.maxCount) {
                exceeded(info.maxCount, "child ${if (info.maxCount == 1L) "tag" else "tags"} of class ${info.qualifiedName}")
            }
        }
        if (available.tags.isEmpty()) {
            (unsupported - supported).forEach { problems += it to "<${it.name}> can not be child of $name" }
        }
        return problems
    }

    /**
     * The members, of [members], that the element has more than once though it may have them once: an actions group, a
     * group or an element with `unlimitedCount = false`; each name is reported once.
     */
    private fun limitedMembers(element: XmlElement, children: List<XmlElement>, members: List<Description>): List<Pair<XmlElement, String>> {
        val problems = mutableListOf<Pair<XmlElement, String>>()
        val reported = HashSet<String>()
        for (child in children) {
            if (child.name in reported) continue
            val member = members.firstOrNull { it.hasEquivalentTag(child) } ?: continue
            val isLimited = member.kind == Kind.ACTIONS_GROUP ||
                (member.kind in LIMITED_KINDS && !member.unlimitedCount)
            if (isLimited && children.count { member.hasEquivalentTag(it) } > 1) {
                problems += element to "<${element.name}> can not have more than 1 <${child.name}>"
                reported += child.name
            }
        }
        return problems
    }

    /** True if the component has the tag's local name; an entry may give the tag with a namespace alias (`alias:name`). */
    private fun hasName(child: XmlElement, qualifiedName: String): Boolean = child.name == qualifiedName.substringAfter(':')

    /** The class of the child: the one a `fragment` or a generic `component` names, else that of its description. */
    private fun childClass(child: XmlElement): ClassInfo? {
        val named = child.attribute(CLASS)?.trim()?.takeIf { it.isNotEmpty() && child.name in NAMING_CLASS }
        return if (named != null) library.find(named) else library.componentClass(child)
    }

    private fun isA(classInfo: ClassInfo, target: String): Boolean = classes.isSubtype(classInfo, library.find(target)?.name ?: target)

    private companion object {
        const val ICON = "icon"
        const val UPLOAD_ICON = "uploadIcon"
        const val CLASS = "class"
        const val ANY_TAG = "\${ANY_TAG}"
        const val ANY_CLASS = "\${ANY_CLASS}"

        /** Studio's `KNOWN_ICONS_ELEMENTS_TAGS`. */
        val ICON_ELEMENTS = setOf(ICON, "clearButtonIcon", "dropdownIcon", "downloadButtonIcon", "dropLabelIcon", UPLOAD_ICON)
        val NAMING_CLASS = setOf("fragment", "component")
        val LIMITED_KINDS = setOf(Kind.ELEMENTS_GROUP, Kind.ELEMENT)
    }
}
