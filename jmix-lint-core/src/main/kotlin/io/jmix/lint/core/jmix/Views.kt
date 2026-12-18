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

package io.jmix.lint.core.jmix

import io.jmix.lint.core.bytecode.ClassInfo
import io.jmix.lint.core.bytecode.ProjectClasses

/** A Flow UI view controller: a `View` subclass annotated with `@ViewController`, as Studio defines it. */
fun ProjectClasses.isViewController(classInfo: ClassInfo): Boolean =
    classInfo.hasAnnotation(FlowUi.VIEW_CONTROLLER) && extends(classInfo, FlowUi.VIEW)

/** A Flow UI fragment controller: a `Fragment` subclass. */
fun ProjectClasses.isFragmentController(classInfo: ClassInfo): Boolean = extends(classInfo, FlowUi.FRAGMENT)

fun ProjectClasses.isViewOrFragmentController(classInfo: ClassInfo): Boolean =
    isViewController(classInfo) || isFragmentController(classInfo)

/** Any `View` or `Fragment` subclass, abstract base classes and views without `@ViewController` included. */
fun ProjectClasses.isViewOrFragment(classInfo: ClassInfo): Boolean =
    extends(classInfo, FlowUi.VIEW) || extends(classInfo, FlowUi.FRAGMENT)

/**
 * A class whose `@Subscribe` and `@Install` methods Jmix runs: any `View` or `Fragment` subclass, as a base class
 * of views passes them on to its subclasses, or an interface, whose default methods the views that implement it
 * get (Spring's `ReflectionUtils.getUniqueDeclaredMethods`, which Jmix's `ReflectionCacheManager` reads them with).
 */
fun ProjectClasses.isHandlerHolder(classInfo: ClassInfo): Boolean = classInfo.isInterface || isViewOrFragment(classInfo)

/**
 * The id of a class annotated with `@ViewController`, as Jmix infers it (`ViewDescriptorUtils.getInferredViewId`):
 * `value`, else `id` of the annotation, else the class name after the last dot (`Outer$Inner` for a nested class).
 * Null for a class without the annotation.
 */
val ClassInfo.inferredViewId: String?
    get() {
        val annotation = annotation(FlowUi.VIEW_CONTROLLER) ?: return null
        return sequenceOf("value", "id").mapNotNull(annotation::string).firstOrNull { it.isNotEmpty() }
            ?: name.substringAfterLast('.')
    }

/**
 * The ids of the views Jmix generates at runtime from `@ListViewTemplate` and `@DetailViewTemplate` on an entity
 * (Jmix 3.0 and later): the `viewId` of the annotation, else the entity name with `.list` or `.detail`, as Studio's
 * `loadFlowViewTemplateDefinitions` gives them, each with the `parentMenu` of its annotation.
 */
fun templateViews(entity: ClassInfo): List<TemplateView> =
    listOf(FlowUi.LIST_VIEW_TEMPLATE to ".list", FlowUi.DETAIL_VIEW_TEMPLATE to ".detail").mapNotNull { (typeName, suffix) ->
        val annotation = entity.annotation(typeName) ?: return@mapNotNull null
        val viewId = annotation.string("viewId")?.takeIf { it.isNotBlank() } ?: (entity.entityName + suffix)
        TemplateView(viewId, annotation.string("parentMenu")?.takeIf { it.isNotBlank() })
    }

/** A view Jmix generates from an entity template annotation, and the menu it adds an item to, if any. */
data class TemplateView(val viewId: String, val parentMenu: String?)
