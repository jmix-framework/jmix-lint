package com.example.actions;

import io.jmix.flowui.action.ActionType;
import io.jmix.flowui.action.list.CreateAction;

/** An action of the application that replaces a Jmix action of the type, and extends it. */
@ActionType("list_create")
public class AppCreateAction<E> extends CreateAction<E> {
}
