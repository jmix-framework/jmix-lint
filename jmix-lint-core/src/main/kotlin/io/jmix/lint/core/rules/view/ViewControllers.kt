package io.jmix.lint.core.rules.view

import io.jmix.lint.core.LintContext
import io.jmix.lint.core.bytecode.AnnotationInfo
import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.MethodInfo
import io.jmix.lint.core.jmix.FlowUi
import io.jmix.lint.core.jmix.isViewOrFragment
import io.jmix.lint.core.resource.XmlDocument
import io.jmix.lint.core.resource.XmlElement

/**
 * Flow UI controllers of the module and their descriptors. A controller's descriptor is the value (else the
 * path) of `@ViewDescriptor` or `@FragmentDescriptor` of the class or a superclass, relative to the package of
 * the class unless it starts with `/`, as Jmix resolves it (`ViewDescriptorUtils.resolveTemplatePath`,
 * `FragmentUtils.resolveDescriptorPath`). Only descriptors among the module's resources are found.
 */
internal class ViewControllers(private val context: LintContext) {

    private val documents: Map<String, XmlDocument> by lazy {
        ViewDescriptors.of(context).groupBy { it.file.resourcePath }.mapValues { it.value.first() }
    }

    private val controllersByDescriptor: Map<String, List<ClassInfo>> by lazy {
        context.classes.projectClasses
            .filter { context.classes.isViewOrFragment(it) }
            .mapNotNull { controller -> descriptor(controller)?.let { it.file.resourcePath to controller } }
            .groupBy({ it.first }, { it.second })
    }

    /** The descriptor of the controller; null if it names none, or the descriptor isn't a resource of the module. */
    fun descriptor(controller: ClassInfo): XmlDocument? = descriptorPath(controller)?.let(documents::get)

    /** The module's view and fragment classes, abstract ones included, whose descriptor is [document]. */
    fun controllers(document: XmlDocument): List<ClassInfo> = controllersByDescriptor[document.file.resourcePath].orEmpty()

    /** All methods of the controller and its superclasses, the controller's first. */
    fun methods(controller: ClassInfo): List<MethodInfo> =
        (listOf(controller) + context.classes.superclasses(controller)).flatMap { it.methods }

    /** The resource path of the controller's descriptor, without a leading `/`; null if it names none. */
    private fun descriptorPath(controller: ClassInfo): String? {
        val annotation = (listOf(controller) + context.classes.superclasses(controller))
            .firstNotNullOfOrNull { it.annotation(FlowUi.VIEW_DESCRIPTOR, FlowUi.FRAGMENT_DESCRIPTOR) }
            ?: return null
        val template = annotation.string("value")?.takeIf { it.isNotEmpty() }
            ?: annotation.string("path")?.takeIf { it.isNotEmpty() }
            ?: return null
        if (template.startsWith(TEMPLATE_PREFIX)) return null
        if (template.startsWith("/")) return template.removePrefix("/")
        val packageDir = controller.packageName.replace('.', '/')
        return if (packageDir.isEmpty()) template else "$packageDir/$template"
    }

    private companion object {
        /** Descriptors that Jmix generates from a view template (`ViewTemplateDescriptorRegistry.PATH_PREFIX`). */
        const val TEMPLATE_PREFIX = "view-template:"
    }
}

/** Elements of a view descriptor. */
internal object DescriptorElements {
    const val ID = "id"

    /** The root element and all elements below it, in document order. */
    fun all(document: XmlDocument): Sequence<XmlElement> = sequenceOf(document.root) + document.root.descendants()

    /** The first element whose `id` is [id]. */
    fun byId(document: XmlDocument, id: String): XmlElement? = all(document).firstOrNull { it.attribute(ID) == id }

    /** The element's ancestors, the parent first. */
    fun ancestors(element: XmlElement): Sequence<XmlElement> = generateSequence(element.parent) { it.parent }

    /** An element of Jmix's own view, fragment or main view schema, not of an add-on's. */
    fun isFlowElement(element: XmlElement): Boolean = element.namespace in ViewDescriptors.NAMESPACES
}

/**
 * A `@Subscribe` annotation: the id of its target, `value` else `id` as Jmix reads it
 * (`ViewDescriptorUtils.getInferredSubscribeId`), its target type and whether the target is required.
 */
internal class Subscription(annotation: AnnotationInfo) {
    val id: String? = (annotation.string("value")?.takeIf { it.isNotEmpty() } ?: annotation.string("id"))
        ?.takeIf { it.isNotBlank() }

    /** `COMPONENT`, `CONTROLLER`, `DATA_LOADER` and so on; `COMPONENT` without an id means the controller. */
    val target: String = annotation.enumConstant("target") ?: COMPONENT

    val required: Boolean = annotation.boolean("required") ?: true

    /** The target is an element of the descriptor: a component, a data container or a data loader. */
    val isDescriptorBased: Boolean
        get() = id != null && target in DESCRIPTOR_TARGETS

    companion object {
        const val COMPONENT = "COMPONENT"
        private val DESCRIPTOR_TARGETS = setOf(COMPONENT, "DATA_CONTAINER", "DATA_LOADER")
    }
}
