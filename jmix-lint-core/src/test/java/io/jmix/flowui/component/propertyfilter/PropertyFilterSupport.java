package io.jmix.flowui.component.propertyfilter;

import io.jmix.core.FileRef;

/** Test stub with the same name as the real type: since Jmix 2.7.5 it gives FileRef operations of its own. */
public class PropertyFilterSupport {

    protected boolean isFileRef(Class<?> type) {
        return FileRef.class.equals(type);
    }
}
