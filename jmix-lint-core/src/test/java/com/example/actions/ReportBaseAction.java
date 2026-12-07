package com.example.actions;

import io.jmix.flowui.action.ActionType;
import io.jmix.flowui.kit.action.BaseAction;

/** An abstract base of an action of the application, with the type of its subclass: Jmix doesn't register it. */
@ActionType("app_report")
public abstract class ReportBaseAction extends BaseAction {
}
