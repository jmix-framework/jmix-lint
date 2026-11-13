package io.jmix.lint.fixtures.views

import com.vaadin.flow.component.html.Span
import com.vaadin.flow.router.Route
import io.jmix.flowui.kit.component.button.JmixButton
import io.jmix.flowui.theme.ThemeUtilityClasses
import io.jmix.flowui.view.View
import io.jmix.flowui.view.ViewController
import org.springframework.transaction.annotation.Transactional

@Route("products")
@ViewController("Product.list")
class ProductListViewKt : View<Span>() { // expect: JmixFlowViewController

    @Transactional
    fun save() { // expect: TransactionalAnnotationUsageInspection
    }

    fun build(): Any = JmixButton() // expect: JmixIncorrectCreateGuiComponent
}

@Route("products")
@ViewController("Product.copy")
class ProductCopyViewKt : View<Span>() // expect: JmixFlowViewController

@ThemeUtilityClasses
object StylesKt {
    const val PRIMARY = "primary"
    val secondary = "secondary" // expect: JmixFlowThemeUtilityClasses
    @JvmField
    val tertiary = "tertiary"
}
