package name.ulbricht.dlx.ui.view;

import static java.util.Objects.requireNonNull;

import java.util.concurrent.Executor;

/// Runs the UI updates for the events of one processor.
///
/// Events come from the simulation thread and are applied later on the UI
/// thread. A stopped processor may still be finishing its last cycle when the view
/// already shows another one, so every processor needs its own instance: after
/// [#stop], neither waiting nor new updates are applied.
public final class ProcessorUpdates {

    private final Executor uiExecutor;
    private volatile boolean stopped;

    /// Creates a new instance.
    ///
    /// @param uiExecutor the executor to use for UI updates, must not be `null`
    public ProcessorUpdates(final Executor uiExecutor) {
        this.uiExecutor = requireNonNull(uiExecutor);
    }

    /// Drops all updates from now on. Must be called on the UI thread.
    public void stop() {
        this.stopped = true;
    }

    /// Runs an update on the UI thread unless the updates are stopped before.
    ///
    /// @param update the update to run, must not be `null`
    public void execute(final Runnable update) {
        requireNonNull(update);
        this.uiExecutor.execute(() -> {
            if (!this.stopped) {
                update.run();
            }
        });
    }
}
