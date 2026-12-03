package io.jmix.flowui.model;

import io.jmix.core.SaveContext;

import java.util.Set;
import java.util.function.Function;

/** Test stub with the same name as the real type. */
@InstallSubject("saveDelegate")
public interface DataContext {

    void setSaveDelegate(Function<SaveContext, Set<Object>> delegate);
}
