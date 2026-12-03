package com.vaadin.flow.component.grid;

import com.vaadin.flow.function.SerializableFunction;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.function.ValueProvider;

/** Test stub with the same name as the real type. */
public class Grid<T> extends Component {

    public Column<T> addColumn(Renderer<T> renderer) {
        return new Column<>();
    }

    public Column<T> addColumn(ValueProvider<T, ?> valueProvider) {
        return new Column<>();
    }

    public <V extends Component> Column<T> addComponentColumn(ValueProvider<T, V> componentProvider) {
        return new Column<>();
    }

    public void setTooltipGenerator(SerializableFunction<T, String> tooltipGenerator) {
    }

    public Object getEditor() {
        return null;
    }

    // A component, as Vaadin's AbstractColumn is
    public static class Column<T> extends Component {

        // Fluent setters, which Studio takes as installation points only for the generators of a column
        public Column<T> setTooltipGenerator(SerializableFunction<T, String> tooltipGenerator) {
            return this;
        }

        public Column<T> setPartNameGenerator(SerializableFunction<T, String> partNameGenerator) {
            return this;
        }
    }
}
