package io.jmix.flowui.kit.meta.action;

import io.jmix.flowui.kit.meta.StudioAction;
import io.jmix.flowui.kit.meta.StudioUiKit;

/** An add-on's actions: their class isn't on the classpath without the add-on. */
@StudioUiKit(requiredDependencies = "io.jmix.bulkeditor:jmix-bulkeditor-starter")
public interface StudioBulkEditorActions {

    @StudioAction(type = "bulked_edit", classFqn = "io.jmix.bulkeditor.action.BulkEditAction")
    void bulkEditAction();
}
