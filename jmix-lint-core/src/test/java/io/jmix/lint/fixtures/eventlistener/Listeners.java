package io.jmix.lint.fixtures.eventlistener;

import com.vaadin.flow.component.html.Span;
import io.jmix.flowui.fragment.Fragment;
import io.jmix.flowui.view.View;
import io.jmix.flowui.view.ViewController;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.event.TransactionalEventListener;

class Listeners {
    @EventListener
    public final void onFinalEvent(Object event) { // expect: JmixInvalidEventListener
    }

    @EventListener
    public void onEvent(Object event) {
    }

    @TransactionalEventListener
    public final void onCommit(Object event) { // expect: JmixInvalidEventListener
    }

    public final void notAListener() {
    }
}

final class FinalListeners {
    @EventListener
    public final void onFinalEvent(Object event) {
    }
}

@ViewController("Listener.view")
class ListenerView extends View<Span> {
    @EventListener
    public final void onUiEvent(Object event) {
    }
}

abstract class ListenerBaseView extends View<Span> {
    @EventListener
    protected final void onBaseUiEvent(Object event) {
    }
}

class ListenerFragment extends Fragment<Span> {
    @EventListener
    public final void onUiEvent(Object event) {
    }
}
