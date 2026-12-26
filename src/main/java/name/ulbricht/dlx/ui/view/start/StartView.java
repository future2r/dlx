package name.ulbricht.dlx.ui.view.start;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.scene.Parent;
import name.ulbricht.dlx.ui.view.Views;

/// Start page with the ways to open a program.
public final class StartView {

    /// {@return the loaded start page}
    public static StartView load() {
        return new StartView(Views.loadController(StartView.class));
    }

    private final StartController controller;

    private StartView(final StartController controller) {
        this.controller = requireNonNull(controller);
    }

    /// {@return the root node of the start page}
    public Parent getRoot() {
        return this.controller.getRoot();
    }

    /// {@return the view model of the start page}
    public StartViewModel getViewModel() {
        return this.controller.getViewModel();
    }

    /// Sets the handler that creates a new program.
    ///
    /// @param handler called without a file
    public void setOnNew(final Runnable handler) {
        this.controller.setOnNew(handler);
    }

    /// Sets the handler that asks for a file and opens it.
    ///
    /// @param handler called without a file
    public void setOnOpen(final Runnable handler) {
        this.controller.setOnOpen(handler);
    }

    /// Sets the handler that asks for a folder and opens it.
    ///
    /// @param handler called without a folder
    public void setOnOpenFolder(final Runnable handler) {
        this.controller.setOnOpenFolder(handler);
    }

    /// Sets the handler that opens a file of the start page.
    ///
    /// @param handler receives the file
    public void setOnOpenFile(final Consumer<Path> handler) {
        this.controller.setOnOpenFile(handler);
    }
}
