package io.jmix.flowui.sys.autowire;

import io.jmix.flowui.view.MessageBundle;

/**
 * Test stub with the same name as the real type. Since Jmix 2.3 it injects a {@link MessageBundle} into a field
 * annotated with {@code @ViewComponent}; the rules tell that version by the reference.
 */
public class ViewElementsDependencyInjector {

    protected MessageBundle createMessageBundle() {
        return new MessageBundle();
    }
}
