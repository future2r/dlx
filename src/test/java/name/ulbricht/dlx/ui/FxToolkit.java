package name.ulbricht.dlx.ui;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

/// Runs JavaFX code in tests without a display.
public final class FxToolkit {

    private static final int TIMEOUT_SECONDS = 30;

    private static boolean started;

    /// Runs an action on the JavaFX application thread and waits for its result. The
    /// first call starts the toolkit.
    ///
    /// @param <T>    the type of the result
    /// @param action the action to run
    /// @return the result of the action
    /// @throws Exception if the action fails or does not finish in time
    public static <T> T call(final Callable<T> action) throws Exception {
        start();
        final var result = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                result.complete(action.call());
            } catch (final Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    /// Runs an action on the JavaFX application thread and waits until it is done.
    ///
    /// @param action the action to run
    /// @throws Exception if the action fails or does not finish in time
    public static void run(final Runnable action) throws Exception {
        call(() -> {
            action.run();
            return null;
        });
    }

    private static synchronized void start() {
        if (!started) {
            System.setProperty("glass.platform", "Headless");
            Platform.startup(() -> { });
            // Keep the toolkit running for the next test when a dialog is closed
            Platform.setImplicitExit(false);
            started = true;
        }
    }

    private FxToolkit() {
    }
}
