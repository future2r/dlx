package name.ulbricht.dlx.ui.scene.control;

import java.util.Optional;
import java.util.function.Function;

import javafx.scene.control.ButtonType;
import javafx.scene.control.TextInputDialog;
import javafx.stage.Window;
import name.ulbricht.dlx.ui.stage.AppIcons;

/// Utility class for dialogs that ask for a single value.
public final class InputDialogs {

    /// Asks for a value. It can be confirmed only while the text is valid.
    ///
    /// @param <T>    the type of the value
    /// @param owner  the owner window of the dialog
    /// @param title  the title of the dialog
    /// @param label  the label in front of the text field
    /// @param text   the text at the beginning
    /// @param parser turns the text into the value, or into an empty result if it is not valid
    /// @return the value, or empty if the dialog was cancelled
    public static <T> Optional<T> ask(final Window owner, final String title, final String label, final String text,
            final Function<String, Optional<T>> parser) {
        final var dialog = new TextInputDialog(text);
        dialog.initOwner(owner);
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setGraphic(null);
        dialog.setContentText(label);
        AppIcons.apply(dialog);
        dialog.getDialogPane().lookupButton(ButtonType.OK).disableProperty()
                .bind(dialog.getEditor().textProperty().map(input -> Boolean.valueOf(parser.apply(input).isEmpty())));
        return dialog.showAndWait().flatMap(parser);
    }

    private InputDialogs() {
        // Private constructor to prevent instantiation.
    }
}
