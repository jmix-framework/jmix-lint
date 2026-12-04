package io.jmix.flowui.kit.meta.actionsgroup;

import io.jmix.flowui.kit.meta.StudioActionsGroup;
import io.jmix.flowui.kit.meta.StudioUiKit;

/** Stub of the action groups of jmix-flowui-kit. */
@StudioUiKit
public interface StudioActionsGroups {

    @StudioActionsGroup(
            actionClassFqn = "io.jmix.flowui.action.view.ViewAction",
            target = {"io.jmix.flowui.view.View"})
    void viewActions();

    @StudioActionsGroup(
            actionClassFqn = "io.jmix.flowui.action.list.ListDataComponentAction",
            target = {"io.jmix.flowui.component.ListDataComponent"})
    void listDataComponentActions();
}
