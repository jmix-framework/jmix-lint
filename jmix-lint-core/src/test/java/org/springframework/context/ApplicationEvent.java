package org.springframework.context;

import java.util.EventObject;

/** Test stub with the same name as the real type. */
public abstract class ApplicationEvent extends EventObject {
    public ApplicationEvent(Object source) {
        super(source);
    }
}
