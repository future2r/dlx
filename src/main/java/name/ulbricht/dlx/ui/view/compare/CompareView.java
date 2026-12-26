package name.ulbricht.dlx.ui.view.compare;

import static java.util.Objects.requireNonNull;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.stage.Window;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.stage.Stages;
import name.ulbricht.dlx.ui.view.View;
import name.ulbricht.dlx.ui.view.Views;

/// Dialog that shows the content of a file and the source of its editor side by side.
public final class CompareView implements View<DialogPane, CompareViewModel> {

    /// Creates a new compare dialog.
    ///
    /// @param owner  the owner window of the dialog, may be `null`
    /// @param name   the name of the file
    /// @param disk   the content of the file
    /// @param source the source of the editor
    /// @return a new dialog
    public static Dialog<Void> dialog(final Window owner, final String name, final String disk, final String source) {
        final var viewModel = new CompareViewModel(disk, source);
        final var view = new CompareView(name, Views.loadController(CompareView.class,
                controllerClass -> controllerClass == CompareController.class
                        ? new CompareController(viewModel)
                        : null));

        final var dialog = Stages.<Void>createDialog(owner, view);
        dialog.setResizable(true);
        dialog.setOnShown(_ -> view.controller.showFirstDifference());
        return dialog;
    }

    private final CompareController controller;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper();

    private CompareView(final String name, final CompareController controller) {
        this.controller = requireNonNull(controller);
        this.title.set(Messages.getString("compare.title").formatted(name));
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
    public CompareViewModel getViewModel() {
        return this.controller.getViewModel();
    }
}
