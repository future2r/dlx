package name.ulbricht.dlx.ui.view;

import java.util.concurrent.Executor;

import javafx.application.Platform;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.service.Console;
import name.ulbricht.dlx.service.Logging;
import name.ulbricht.dlx.service.Services;

/// Provides shared resources required by views. Factory methods can be
/// referenced from FXML via `fx:factory`.
public final class ViewServices {

    private static final Executor UI_EXECUTOR = new ThrottledExecutor(Platform::runLater,
            Platform::isFxApplicationThread);

    /// {@return an executor that executes tasks on the JavaFX application thread and
    /// slows down background threads that submit too many of them}
    public static Executor uiExecutor() {
        return UI_EXECUTOR;
    }

    /// {@return the shared user preferences instance}
    public static UserPreferences userPreferences() {
        return Services.userPreferences();
    }

    /// {@return the shared log store instance}
    public static Logging logStore() {
        return Services.logging();
    }

    /// {@return the shared console service instance}
    public static Console console() {
        return Services.console();
    }

    /// Private constructor to prevent instantiation.
    private ViewServices() {
    }
}
