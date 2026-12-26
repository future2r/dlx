package name.ulbricht.dlx.ui.view.folder;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.value.ObservableValue;
import javafx.scene.Parent;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.view.View;
import name.ulbricht.dlx.ui.view.Views;

/// View for displaying the source files of a folder and its subfolders.
public final class FolderView implements View<Parent, FolderViewModel> {

    /// Loads the folder view from the FXML file.
    ///
    /// @param folder  the folder to show; the view follows its changes until it is disposed
    /// @param actions changes the files and folders
    /// @return the configured folder view
    public static FolderView load(final ObservableValue<Path> folder, final FolderActions actions) {
        return new FolderView(Views.loadController(FolderView.class,
                controllerClass -> controllerClass == FolderController.class
                        ? new FolderController(folder, actions)
                        : null), folder);
    }

    private final FolderController controller;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(Messages.getString("folder.title"));
    private final ReadOnlyStringWrapper description = new ReadOnlyStringWrapper();

    private FolderView(final FolderController controller, final ObservableValue<Path> folder) {
        this.controller = requireNonNull(controller);
        this.description.bind(folder.map(Path::toString).orElse(this.title.get()));
    }

    @Override
    public ReadOnlyStringProperty titleProperty() {
        return this.title.getReadOnlyProperty();
    }

    @Override
    public ReadOnlyStringProperty descriptionProperty() {
        return this.description.getReadOnlyProperty();
    }

    @Override
    public Parent getRoot() {
        return this.controller.getRoot();
    }

    @Override
    public FolderViewModel getViewModel() {
        return this.controller.getViewModel();
    }

    @Override
    public void dispose() {
        this.description.unbind();
        this.controller.dispose();
    }

    /// Sets the action that opens a file the user has chosen.
    ///
    /// @param handler receives the path of the file
    public void setOnOpenFile(final Consumer<Path> handler) {
        this.controller.setOnOpenFile(handler);
    }
}
