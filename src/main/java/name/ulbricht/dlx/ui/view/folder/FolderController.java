package name.ulbricht.dlx.ui.view.folder;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Window;
import javafx.util.Subscription;
import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.io.SourceFolder;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.scene.control.Alerts;
import name.ulbricht.dlx.ui.stage.AppIcons;

/// Controller for the folder view.
public final class FolderController {

    /// A change of a file or folder that can fail.
    @FunctionalInterface
    private interface Change {
        void run() throws IOException;
    }

    /// Creates a file or folder.
    @FunctionalInterface
    private interface Creation {
        void create(Path path) throws IOException;
    }

    private final ObservableValue<Path> folder;
    private final FolderActions actions;
    // A new or renamed file or folder, which is selected as soon as the tree contains it
    private Path pathToSelect;
    private Subscription folderSubscription = Subscription.EMPTY;

    @FXML
    private Parent folderRoot;

    @FXML
    private FolderViewModel viewModel;

    @FXML
    private TreeView<Path> folderTreeView;

    @FXML
    private MenuItem renameMenuItem;

    @FXML
    private MenuItem deleteMenuItem;

    private Consumer<Path> onOpenFile = _ -> { };

    /// Creates a new folder controller instance.
    ///
    /// @param folder  the folder to show
    /// @param actions changes the files and folders
    FolderController(final ObservableValue<Path> folder, final FolderActions actions) {
        this.folder = requireNonNull(folder);
        this.actions = requireNonNull(actions);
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
        this.viewModel.setOnChanged(() -> Platform.runLater(this::updateSelection));
        this.folderTreeView.rootProperty().bind(this.viewModel.rootProperty());
        this.folderSubscription = this.folder.subscribe(this.viewModel::setFolder);

        this.folderTreeView.getSelectionModel().selectedItemProperty().subscribe(_ -> {
            final var unchangeable = getChangeableItem().isEmpty();
            this.renameMenuItem.setDisable(unchangeable);
            this.deleteMenuItem.setDisable(unchangeable);
        });
    }

    private void updateSelection() {
        if (this.pathToSelect != null) {
            findItem(this.viewModel.getRoot(), this.pathToSelect).ifPresent(item -> {
                this.pathToSelect = null;
                this.folderTreeView.getSelectionModel().select(item);
                this.folderTreeView.scrollTo(this.folderTreeView.getRow(item));
            });
        }
        focusSelectedRow();
    }

    private static Optional<TreeItem<Path>> findItem(final TreeItem<Path> item, final Path path) {
        if (item == null || path.equals(item.getValue())) {
            return Optional.ofNullable(item);
        }
        return item.getChildren().stream().flatMap(child -> findItem(child, path).stream()).findFirst();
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

    /// The context menu does not show these keys: its accelerators would work in the whole window,
    /// where the delete key belongs to the editor.
    @FXML
    private void handleKeyPressed(final KeyEvent event) {
        switch (event.getCode()) {
            case ENTER -> openFile(this.folderTreeView.getSelectionModel().getSelectedItem());
            case F2 -> handleRename();
            case DELETE -> handleDelete();
            default -> {
                return;
            }
        }
        event.consume();
    }

    @FXML
    private void handleNewFile() {
        create("folder.newFile.title", text -> SourceFolder.toFileName(text, SourceFile.FILE_EXTENSION), file -> {
            this.actions.createFile(file);
            this.onOpenFile.accept(file);
        });
    }

    @FXML
    private void handleNewFolder() {
        create("folder.newFolder.title", SourceFolder::toFolderName, this.actions::createFolder);
    }

    /// Creates something in the selected folder or next to the selected file.
    private void create(final String titleKey, final Function<String, Optional<String>> toName,
            final Creation creation) {
        final var selected = this.folderTreeView.getSelectionModel().getSelectedItem();
        final var item = selected == null ? this.viewModel.getRoot() : selected;
        if (item == null) {
            return;
        }
        final var parent = item.isLeaf() ? item.getParent() : item;
        askForName(titleKey, "", toName).map(parent.getValue()::resolve).ifPresent(path -> {
            change(path, () -> creation.create(path));
            parent.setExpanded(true);
        });
    }

    @FXML
    private void handleRename() {
        getChangeableItem().ifPresent(item -> {
            final var path = item.getValue();
            final var name = item.getName();
            final Function<String, Optional<String>> toName = item.isFolder() ? SourceFolder::toFolderName
                    : text -> SourceFolder.toFileName(text, name.substring(name.lastIndexOf('.')));
            askForName("folder.rename.title", name, toName).filter(newName -> !newName.equals(name))
                    .map(path::resolveSibling)
                    .ifPresent(target -> change(target, () -> this.actions.rename(path, target)));
        });
    }

    @FXML
    private void handleDelete() {
        getChangeableItem().ifPresent(item -> {
            final var message = Messages.getString("folder.delete.confirm").formatted(item.getName());
            Alerts.warning(getWindow(), message, Messages.getString("folder.delete.proceed")).showAndWait()
                    .filter(button -> button.getButtonData() == ButtonData.OK_DONE)
                    .ifPresent(_ -> change(null, () -> this.actions.delete(item.getValue())));
        });
    }

    /// {@return the selected item, unless it is the shown folder itself}
    private Optional<FolderItem> getChangeableItem() {
        return this.folderTreeView.getSelectionModel().getSelectedItem() instanceof final FolderItem item
                && item.getParent() != null ? Optional.of(item) : Optional.empty();
    }

    private Optional<String> askForName(final String titleKey, final String name,
            final Function<String, Optional<String>> toName) {
        final var dialog = new TextInputDialog(name);
        dialog.initOwner(getWindow());
        dialog.setTitle(Messages.getString(titleKey));
        dialog.setHeaderText(null);
        dialog.setGraphic(null);
        dialog.setContentText(Messages.getString("folder.name.text"));
        AppIcons.apply(dialog);
        dialog.getDialogPane().lookupButton(ButtonType.OK).disableProperty()
                .bind(dialog.getEditor().textProperty().map(text -> Boolean.valueOf(toName.apply(text).isEmpty())));
        return dialog.showAndWait().flatMap(toName);
    }

    /// Changes something on the disk and shows the result.
    ///
    /// @param result the path to select afterwards, or `null` for none
    /// @param change the change
    private void change(final Path result, final Change change) {
        try {
            this.pathToSelect = result;
            change.run();
        } catch (final IOException ex) {
            this.pathToSelect = null;
            Alerts.error(getWindow(), errorMessage(ex)).showAndWait();
        }
        this.viewModel.refresh();
    }

    private static String errorMessage(final IOException ex) {
        return switch (ex) {
            case FileAlreadyExistsException _ ->
                Messages.getString("folder.error.exists").formatted(ex.getMessage());
            case DirectoryNotEmptyException _ ->
                Messages.getString("folder.error.notEmpty").formatted(ex.getMessage());
            default -> Messages.getString("folder.error").formatted(ex.getMessage());
        };
    }

    private Window getWindow() {
        return this.folderRoot.getScene().getWindow();
    }

    private void openFile(final TreeItem<?> item) {
        if (item instanceof final FolderItem file && !file.isFolder()) {
            this.onOpenFile.accept(file.getValue());
        }
    }
}
