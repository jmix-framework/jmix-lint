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
