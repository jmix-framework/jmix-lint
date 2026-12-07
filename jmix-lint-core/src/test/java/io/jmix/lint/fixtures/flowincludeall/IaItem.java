package io.jmix.lint.fixtures.flowincludeall;

import io.jmix.core.metamodel.annotation.JmixEntity;

@JmixEntity(name = "ia_Item")
public class IaItem {
    private String name;

    private Double price;

    private String secret;
}
