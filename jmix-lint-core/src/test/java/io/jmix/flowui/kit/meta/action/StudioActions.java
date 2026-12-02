package io.jmix.flowui.kit.meta.action;

import io.jmix.flowui.kit.meta.StudioAction;
import io.jmix.flowui.kit.meta.StudioUiKit;

/** Stub of the actions of jmix-flowui-kit: the base action has no type. */
@StudioUiKit
public interface StudioActions {

    @StudioAction(classFqn = "io.jmix.flowui.kit.action.BaseAction")
    void baseAction();

    @StudioAction(type = "list_create", classFqn = "io.jmix.flowui.action.list.CreateAction")
    void createAction();

    @StudioAction(type = "view_close", classFqn = "io.jmix.flowui.action.view.ViewCloseAction")
    void viewCloseAction();
}
