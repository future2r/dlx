package name.ulbricht.dlx.ui.view.search;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.value.ObservableValue;
import javafx.scene.Parent;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.view.View;
import name.ulbricht.dlx.ui.view.Views;
import name.ulbricht.dlx.util.TextPosition;

/// View that searches a text in all source files of a folder and in the open editors.
public final class SearchView implements View<Parent, SearchViewModel> {

    /// Loads the search view from the FXML file.
    ///
    /// @param folder      the folder to search, which may have no value
    /// @param openSources supplies the current texts of the open editors
    /// @return the configured search view
    public static SearchView load(final ObservableValue<Path> folder, final Supplier<List<OpenSource>> openSources) {
        return new SearchView(Views.loadController(SearchView.class,
                controllerClass -> controllerClass == SearchController.class
                        ? new SearchController(folder, openSources)
                        : null));
    }

    private final SearchController controller;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(Messages.getString("search.title"));

    private SearchView(final SearchController controller) {
        this.controller = requireNonNull(controller);
    }

    @Override
    public ReadOnlyStringProperty titleProperty() {
        return this.title.getReadOnlyProperty();
    }

    @Override
    public Parent getRoot() {
        return this.controller.getRoot();
    }

    @Override
    public SearchViewModel getViewModel() {
        return this.controller.getViewModel();
    }

    @Override
    public void dispose() {
        this.controller.dispose();
    }

    /// Moves the focus to the field with the text to find.
    public void requestFocus() {
        this.controller.requestFocus();
    }

    /// Sets the action that shows a match the user has chosen.
    ///
    /// @param handler receives the file or editor and the position of the match
    public void setOnOpenMatch(final BiConsumer<SearchResult, TextPosition> handler) {
        this.controller.setOnOpenMatch(handler);
    }
}
