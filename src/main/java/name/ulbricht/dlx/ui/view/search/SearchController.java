package name.ulbricht.dlx.ui.view.search;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import javafx.beans.value.ObservableValue;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import name.ulbricht.dlx.util.TextPosition;
import name.ulbricht.dlx.util.TextSearch;

/// Controller for the search view.
public final class SearchController {

    private final ObservableValue<Path> folder;
    private final Supplier<List<OpenSource>> openSources;

    @FXML
    private Parent searchRoot;

    @FXML
    private SearchViewModel viewModel;

    @FXML
    private TextField queryField;

    @FXML
    private ToggleButton matchCaseToggleButton;

    @FXML
    private ToggleButton wholeWordToggleButton;

    @FXML
    private Label statusLabel;

    @FXML
    private TreeView<SearchItem> searchTreeView;

    private BiConsumer<SearchResult, TextPosition> onOpenMatch = (_, _) -> { };

    /// Creates a new search controller instance.
    ///
    /// @param folder      the folder to search
    /// @param openSources supplies the current texts of the open editors
    SearchController(final ObservableValue<Path> folder, final Supplier<List<OpenSource>> openSources) {
        this.folder = requireNonNull(folder);
        this.openSources = requireNonNull(openSources);
    }

    @FXML
    private void initialize() {
        this.searchTreeView.setRoot(this.viewModel.getRoot());
        this.statusLabel.textProperty().bind(this.viewModel.statusProperty());
    }

    /// {@return the root node of the search view}
    Parent getRoot() {
        return this.searchRoot;
    }

    /// {@return the view model associated with this controller}
    SearchViewModel getViewModel() {
        return this.viewModel;
    }

    void dispose() {
        this.viewModel.cancel();
    }

    void requestFocus() {
        this.queryField.requestFocus();
        this.queryField.selectAll();
    }

    void setOnOpenMatch(final BiConsumer<SearchResult, TextPosition> handler) {
        this.onOpenMatch = requireNonNull(handler);
    }

    @FXML
    private void handleSearch() {
        this.viewModel.search(new TextSearch(this.queryField.getText(), this.matchCaseToggleButton.isSelected(),
                this.wholeWordToggleButton.isSelected()), this.folder.getValue(), this.openSources.get());
    }

    @FXML
    private void handleRowAction(final ActionEvent event) {
        if (event.getSource() instanceof final TreeCell<?> cell) {
            openMatch(cell.getTreeItem());
        }
    }

    @FXML
    private void handleKeyPressed(final KeyEvent event) {
        if (event.getCode() == KeyCode.ENTER) {
            openMatch(this.searchTreeView.getSelectionModel().getSelectedItem());
            event.consume();
        }
    }

    private void openMatch(final TreeItem<?> treeItem) {
        if (treeItem != null && treeItem.getValue() instanceof final SearchItem item && item.match() != null) {
            this.onOpenMatch.accept(item.result(), item.match().position());
        }
    }
}
