package io.jmix.lint.fixtures.flowincludeall;

import io.jmix.core.metamodel.annotation.JmixEntity;

import java.util.List;

@JmixEntity(name = "ia_ItemGroup")
public class IaItemGroup {
    private String title;

    private List<IaItem> items;
}
