package io.jmix.lint.fixtures.flowviews;

import io.jmix.core.metamodel.annotation.JmixEntity;

import java.util.List;

/** A DTO entity without a data store: its loaders load what a delegate returns. */
@JmixEntity
public class FvDto {
    private String name;

    private List<FvDtoItem> items;

    private List<FvLine> lines;
}
