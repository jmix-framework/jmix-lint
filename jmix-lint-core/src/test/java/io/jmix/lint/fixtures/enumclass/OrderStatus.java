package io.jmix.lint.fixtures.enumclass;

import io.jmix.core.metamodel.datatype.EnumClass;

public enum OrderStatus implements EnumClass<String> {
    NEW("N"),
    DONE("D");

    private final String id;

    OrderStatus(String id) {
        this.id = id;
    }

    @Override
    public String getId() {
        return id;
    }
}
