package name.ulbricht.dlx.ui.view.quickopen;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/// Controller for the quick open dialog.
public final class QuickOpenController {

    private final Path folder;
    private final List<Path> recentFiles;

    @FXML
    private DialogPane quickOpenRoot;

    @FXML
    private QuickOpenViewModel viewModel;

    @FXML
    private TextField queryField;

    @FXML
    private ListView<QuickOpenItem> filesListView;

    @FXML
    private Label statusLabel;

    /// Creates a new controller instance.
    ///
    /// @param folder      the open folder, or `null` for none
    /// @param recentFiles the recent files
    QuickOpenController(final Path folder, final List<Path> recentFiles) {
        this.folder = folder;
        this.recentFiles = requireNonNull(recentFiles);
    }

    @FXML
    private void initialize() {
        this.statusLabel.textProperty().bind(this.viewModel.statusProperty());
        openButton().disableProperty()
                .bind(this.filesListView.getSelectionModel().selectedItemProperty().isNull());

        this.viewModel.itemsProperty().subscribe(this::showItems);
        this.queryField.textProperty().subscribe(text -> {
            this.viewModel.setQuery(text);
            select(0);
        });
        // The text field itself would move the caret
        this.queryField.addEventFilter(KeyEvent.KEY_PRESSED, this::moveSelection);

        this.viewModel.load(this.folder, this.recentFiles);
    }

    /// {@return the dialog pane}
    DialogPane getRoot() {
        return this.quickOpenRoot;
    }

    /// {@return the view model associated with this controller}
    QuickOpenViewModel getViewModel() {
        return this.viewModel;
    }

    void dispose() {
        this.viewModel.cancel();
    }

    void requestFocus() {
        this.queryField.requestFocus();
    }

    /// {@return the file the user has selected}
    Optional<Path> getSelectedFile() {
        return Optional.ofNullable(this.filesListView.getSelectionModel().getSelectedItem()).map(QuickOpenItem::file);
    }

    private Button openButton() {
        return (Button) this.quickOpenRoot.lookupButton(ButtonType.OK);
    }

    private void showItems(final List<QuickOpenItem> items) {
        final var selection = this.filesListView.getSelectionModel();
        // More files were found: the best one is preselected until the user selects another one
        final var selected = selection.getSelectedIndex() > 0 ? selection.getSelectedItem() : null;
        this.filesListView.getItems().setAll(items);
        select(selected == null ? 0 : Math.max(0, items.indexOf(selected)));
    }

    private void select(final int index) {
        if (index < this.filesListView.getItems().size()) {
            this.filesListView.getSelectionModel().clearAndSelect(index);
            this.filesListView.scrollTo(index);
        }
    }

    private void moveSelection(final KeyEvent event) {
        final var index = this.filesListView.getSelectionModel().getSelectedIndex();
        if (event.getCode() == KeyCode.DOWN) {
            select(index + 1);
            event.consume();
        } else if (event.getCode() == KeyCode.UP) {
            select(Math.max(0, index - 1));
            event.consume();
        }
    }

    @FXML
    private void handleRowAction() {
        openButton().fire();
    }

    @FXML
    private void handleKeyPressed(final KeyEvent event) {
        if (event.getCode() == KeyCode.ENTER) {
            openButton().fire();
            event.consume();
        }
    }
}
