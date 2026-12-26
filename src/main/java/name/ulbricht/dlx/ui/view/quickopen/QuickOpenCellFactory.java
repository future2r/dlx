package name.ulbricht.dlx.ui.view.quickopen;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.util.Callback;
import name.ulbricht.dlx.ui.i18n.Messages;

/// Factory for list cells that show the name and the folder of a file.
public final class QuickOpenCellFactory implements Callback<ListView<QuickOpenItem>, ListCell<QuickOpenItem>> {

    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new SimpleObjectProperty<>();

    /// Creates a new instance.
    public QuickOpenCellFactory() {
    }

    /// {@return the property with the handler of a double click on a file}
    public ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return this.onAction;
    }

    /// {@return the handler of a double click on a file}
    public EventHandler<ActionEvent> getOnAction() {
        return this.onAction.get();
    }

    /// Sets the handler of a double click on a file.
    ///
    /// @param handler the handler to set
    public void setOnAction(final EventHandler<ActionEvent> handler) {
        this.onAction.set(handler);
    }

    @Override
    public ListCell<QuickOpenItem> call(final ListView<QuickOpenItem> param) {
        final var cell = new ListCell<QuickOpenItem>() {
            @Override
            protected void updateItem(final QuickOpenItem item, final boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else if (item.location().isEmpty()) {
                    setText(item.name());
                } else {
                    setText(Messages.getString("quickOpen.file.pattern").formatted(item.name(), item.location()));
                }
            }
        };
        cell.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && !cell.isEmpty() && getOnAction() != null) {
                getOnAction().handle(new ActionEvent(cell, event.getTarget()));
            }
        });
        return cell;
    }
}
