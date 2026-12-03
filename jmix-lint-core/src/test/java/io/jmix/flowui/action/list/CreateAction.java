package io.jmix.flowui.action.list;

import io.jmix.flowui.kit.action.BaseAction;

import java.util.function.Consumer;

public class CreateAction<E> extends BaseAction {

    public void setAfterSaveHandler(Consumer<E> afterSaveHandler) {
    }
}
