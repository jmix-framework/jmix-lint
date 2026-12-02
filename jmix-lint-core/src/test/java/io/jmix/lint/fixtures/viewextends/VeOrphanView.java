package io.jmix.lint.fixtures.viewextends;

import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

/** Its descriptor extends one that isn't found. */
@ViewController("ve_OrphanView")
@ViewDescriptor("ve-orphan-view.xml")
public class VeOrphanView extends StandardView {
}
