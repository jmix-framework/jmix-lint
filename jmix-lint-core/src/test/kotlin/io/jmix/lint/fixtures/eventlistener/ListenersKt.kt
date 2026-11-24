package io.jmix.lint.fixtures.eventlistener

import com.vaadin.flow.component.html.Span
import io.jmix.flowui.view.View
import io.jmix.flowui.view.ViewController
import org.springframework.context.event.EventListener

class ListenersKt {
    @EventListener
    fun onEvent(event: Any) {
    }
}

open class OpenListenersKt {
    @EventListener
    fun onFinalEvent(event: Any) { // expect: JmixInvalidEventListener
    }

    @EventListener
    open fun onEvent(event: Any) {
    }
}

@ViewController("ListenerKt.view")
class ListenerViewKt : View<Span>() {
    @EventListener
    fun onUiEvent(event: Any) {
    }
}
