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
