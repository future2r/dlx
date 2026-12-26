package name.ulbricht.dlx.ui.view.quickopen;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.List;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.stage.Window;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.stage.Stages;
import name.ulbricht.dlx.ui.view.View;
import name.ulbricht.dlx.ui.view.Views;

/// Dialog that finds a file of the open folder or a recent file by a part of its name.
public final class QuickOpenView implements View<DialogPane, QuickOpenViewModel> {

    /// Creates a new quick open dialog.
    ///
    /// @param owner       the owner window of the dialog, may be `null`
    /// @param folder      the open folder, or `null` for none
    /// @param recentFiles the recent files, which are offered first
    /// @return a new dialog, whose result is the file to open
    public static Dialog<Path> dialog(final Window owner, final Path folder, final List<Path> recentFiles) {
        final var view = new QuickOpenView(Views.loadController(QuickOpenView.class,
                controllerClass -> controllerClass == QuickOpenController.class
                        ? new QuickOpenController(folder, recentFiles)
                        : null));

        final var dialog = Stages.<Path>createDialog(owner, view);
        dialog.setResizable(true);
        dialog.setResultConverter(button -> button == ButtonType.OK
                ? view.controller.getSelectedFile().orElse(null)
                : null);
        dialog.setOnShown(_ -> view.controller.requestFocus());
        dialog.setOnHidden(_ -> view.dispose());
        return dialog;
    }

    private final QuickOpenController controller;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(Messages.getString("quickOpen.title"));

    private QuickOpenView(final QuickOpenController controller) {
        this.controller = requireNonNull(controller);
    }

    @Override
    public ReadOnlyStringProperty titleProperty() {
        return this.title.getReadOnlyProperty();
    }

    @Override
    public DialogPane getRoot() {
        return this.controller.getRoot();
    }

    @Override
    public QuickOpenViewModel getViewModel() {
        return this.controller.getViewModel();
    }

    @Override
    public void dispose() {
        this.controller.dispose();
    }
}
