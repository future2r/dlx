package name.ulbricht.dlx.ui.view.editor;

import static java.util.Objects.requireNonNull;

import javafx.beans.value.ObservableValue;
import javafx.scene.Parent;
import jfx.incubator.scene.control.richtext.CodeArea;
import name.ulbricht.dlx.ui.view.Views;

/// The bar of an editor that finds and replaces text. It is hidden until it is shown for the first time.
final class FindView {

    /// Loads the bar from the FXML file.
    ///
    /// @param codeArea the text to search
    /// @param source   the source code in the code area
    /// @return the hidden bar
    static FindView load(final CodeArea codeArea, final ObservableValue<String> source) {
        final var controller = Views.<FindController>loadController(FindView.class);
        controller.connect(codeArea, source);
        return new FindView(controller);
    }

    private final FindController controller;

    private FindView(final FindController controller) {
        this.controller = requireNonNull(controller);
    }

    /// {@return the root node of the bar}
    Parent getRoot() {
        return this.controller.getRoot();
    }

    /// Shows the bar. Text selected in a single line becomes the text to find.
    ///
    /// @param replace whether to show the row that replaces matches
    void show(final boolean replace) {
        this.controller.show(replace);
    }

    /// Selects the next match, after the last one the first.
    void findNext() {
        this.controller.findNext();
    }

    /// Selects the previous match, before the first one the last.
    void findPrevious() {
        this.controller.findPrevious();
    }

    /// Releases the code area.
    void dispose() {
        this.controller.dispose();
    }
}
