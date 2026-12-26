package name.ulbricht.dlx.ui.scene.control;

import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;
import name.ulbricht.dlx.ui.stage.AppIcons;

/// Utility class for creating and managing alert dialogs in the application.
public final class Alerts {

    /// Creates an information alert with the specified owner and message.
    ///
    /// @param owner the owner window of the alert
    /// @param msg   the message to display in the alert
    /// @return the created Alert instance
    public static Alert info(final Window owner, final String msg) {
        final var alert = new Alert(AlertType.INFORMATION);
        alert.initOwner(owner);
        alert.setHeaderText(null);
        alert.setContentText(msg);
        AppIcons.apply(alert);

        return alert;
    }

    /// Creates an error alert with the specified owner and message.
    ///
    /// @param owner the owner window of the alert
    /// @param msg   the message to display in the alert
    /// @return the configured alert, ready to be shown
    public static Alert error(final Window owner, final String msg) {
        final var alert = new Alert(AlertType.ERROR);
        alert.initOwner(owner);
        alert.setHeaderText(null);
        alert.setContentText(msg);
        AppIcons.apply(alert);

        return alert;
    }

    /// Creates a confirmation alert with Yes, No, and Cancel buttons.
    ///
    /// @param owner   the owner window of the alert
    /// @param message the content message
    /// @return the created Alert instance
    public static Alert confirmation(final Window owner, final String message) {
        final var alert = new Alert(AlertType.CONFIRMATION);
        alert.initOwner(owner);
        alert.setHeaderText(null);
        alert.setContentText(message);
        AppIcons.apply(alert);
        alert.getButtonTypes().setAll(ButtonType.YES, ButtonType.NO, ButtonType.CANCEL);
        return alert;
    }

    /// Creates a warning about an action that loses something. Cancel is the default button.
    ///
    /// @param owner   the owner window of the alert
    /// @param message the content message
    /// @param proceed the text of the button that performs the action; it has the button data
    ///                [ButtonData#OK_DONE]
    /// @return the created Alert instance
    public static Alert warning(final Window owner, final String message, final String proceed) {
        final var alert = new Alert(AlertType.WARNING);
        alert.initOwner(owner);
        alert.setHeaderText(null);
        alert.setContentText(message);
        AppIcons.apply(alert);
        final var proceedType = new ButtonType(proceed, ButtonData.OK_DONE);
        alert.getButtonTypes().setAll(proceedType, ButtonType.CANCEL);
        ((Button) alert.getDialogPane().lookupButton(proceedType)).setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        return alert;
    }

    private Alerts() {
        // Private constructor to prevent instantiation.
    }
}
