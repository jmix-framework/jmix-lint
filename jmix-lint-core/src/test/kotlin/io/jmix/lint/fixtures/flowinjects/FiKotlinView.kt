package io.jmix.lint.fixtures.flowinjects

import io.jmix.flowui.kit.component.button.JmixButton
import io.jmix.flowui.view.Install
import io.jmix.flowui.view.StandardView
import io.jmix.flowui.view.ViewComponent
import io.jmix.flowui.view.ViewController
import io.jmix.flowui.view.ViewDescriptor

@ViewController("fi_KotlinView")
@ViewDescriptor("fi-injects-view.xml")
class FiKotlinView : StandardView() {

    @ViewComponent
    private lateinit var saveBtn: JmixButton

    @ViewComponent
    private lateinit var missingKtBtn: JmixButton // expect: JmixScreenControllerInjects

    @Install(to = "missingKtBtn", subject = "tooltipGenerator")
    private fun missingKtBtnTooltipGenerator(item: Any): String = "" // expect: JmixInvalidInstalledDelegate, expect: JmixInvalidInstalledDelegate
}
