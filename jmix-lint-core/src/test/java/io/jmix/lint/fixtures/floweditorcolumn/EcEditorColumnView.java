package io.jmix.lint.fixtures.floweditorcolumn;

import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.grid.Grid;
import io.jmix.flowui.component.grid.DataGridColumn;
import io.jmix.flowui.component.grid.DataGridColumnVisibilityChangedEvent;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.Install;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;

/**
 * The `editorActionsColumn` of a grid is a `DataGridColumn`, as Jmix creates it, not the kit's `EditorActionsColumn`,
 * which only describes the element: with or without a key.
 */
@ViewController("ec_EditorColumnView")
@ViewDescriptor("ec-editor-column-view.xml")
public class EcEditorColumnView extends StandardView {

    @ViewComponent("itemsGrid.editorActionsColumn")
    private DataGridColumn<Object> editorColumn;

    @ViewComponent("itemsGrid.editorActionsColumn")
    private Grid.Column<Object> editorGridColumn;

    @ViewComponent("keyedGrid.edit")
    private DataGridColumn<Object> keyedEditorColumn;

    @ViewComponent("itemsGrid.editorActionsColumn")
    private JmixButton wrongEditorColumn; // expect: JmixScreenControllerInjects

    // An event that only DataGridColumn has
    @Subscribe("itemsGrid.editorActionsColumn")
    public void onEditorColumnVisibilityChanged(final DataGridColumnVisibilityChangedEvent<Object> event) {
    }

    // An event a DataGridColumn doesn't have
    @Subscribe("itemsGrid.editorActionsColumn")
    public void onEditorColumnClick(final ClickEvent<JmixButton> event) { // expect: JmixInvalidEventHandler
    }

    @Install(to = "itemsGrid.editorActionsColumn", subject = "tooltipGenerator")
    protected String editorColumnTooltipGenerator(Object item) {
        return "";
    }
}
