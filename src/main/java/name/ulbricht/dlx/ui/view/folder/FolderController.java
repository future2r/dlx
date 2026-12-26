package name.ulbricht.dlx.ui.view.folder;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.util.Subscription;

/// Controller for the folder view.
public final class FolderController {

    private final ObservableValue<Path> folder;
    private Subscription folderSubscription = Subscription.EMPTY;

    @FXML
    private Parent folderRoot;

    @FXML
    private FolderViewModel viewModel;

    @FXML
    private TreeView<Path> folderTreeView;

    private Consumer<Path> onOpenFile = _ -> { };

    /// Creates a new folder controller instance.
    ///
    /// @param folder the folder to show
    FolderController(final ObservableValue<Path> folder) {
        this.folder = requireNonNull(folder);
    }

    @FXML
    private void initialize() {
        // The tree would expand and read everything in the folder. Only a filter comes before it.
        this.folderTreeView.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.MULTIPLY) {
                event.consume();
            }
        });
        // The tree moves the focused row later, but wrongly after more than one change
        this.viewModel.setOnChanged(() -> Platform.runLater(this::focusSelectedRow));
        this.folderTreeView.rootProperty().bind(this.viewModel.rootProperty());
        this.folderSubscription = this.folder.subscribe(this.viewModel::setFolder);
    }

    private void focusSelectedRow() {
        final var row = this.folderTreeView.getSelectionModel().getSelectedIndex();
        if (row >= 0) {
            this.folderTreeView.getFocusModel().focus(row);
        }
    }

    /// {@return the root node of the folder view}
    Parent getRoot() {
        return this.folderRoot;
    }

    /// {@return the view model associated with this controller}
    FolderViewModel getViewModel() {
        return this.viewModel;
    }

    void dispose() {
        this.folderSubscription.unsubscribe();
    }

    void setOnOpenFile(final Consumer<Path> handler) {
        this.onOpenFile = requireNonNull(handler);
    }

    @FXML
    private void handleRowAction(final ActionEvent event) {
        if (event.getSource() instanceof final TreeCell<?> cell) {
            openFile(cell.getTreeItem());
        }
    }

    @FXML
    private void handleKeyPressed(final KeyEvent event) {
        if (event.getCode() == KeyCode.ENTER) {
            openFile(this.folderTreeView.getSelectionModel().getSelectedItem());
            event.consume();
        }
    }

    private void openFile(final TreeItem<?> item) {
        if (item instanceof final FolderItem file && !file.isFolder()) {
            this.onOpenFile.accept(file.getValue());
        }
    }
}
