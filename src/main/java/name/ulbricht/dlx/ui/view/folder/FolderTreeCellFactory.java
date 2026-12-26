package name.ulbricht.dlx.ui.view.folder;

import java.nio.file.Path;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeView;
import javafx.util.Callback;

/// Factory for creating tree cells in the folder view.
public final class FolderTreeCellFactory implements Callback<TreeView<Path>, TreeCell<Path>> {

    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new SimpleObjectProperty<>();

    /// Creates a new instance.
    public FolderTreeCellFactory() {
    }

    /// {@return the action handler property for tree cells}
    public ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return this.onAction;
    }

    /// {@return the action handler for tree cells}
    public EventHandler<ActionEvent> getOnAction() {
        return this.onAction.get();
    }

    /// Sets the action handler for tree cells.
    ///
    /// @param handler the action handler to set
    public void setOnAction(final EventHandler<ActionEvent> handler) {
        this.onAction.set(handler);
    }

    @Override
    public TreeCell<Path> call(final TreeView<Path> param) {
        final var cell = new FolderTreeCell();

        final var handler = this.getOnAction();
        if (handler != null) {
            cell.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !cell.isEmpty()) {
                    handler.handle(new ActionEvent(cell, event.getTarget()));
                }
            });
        }

        return cell;
    }
}
