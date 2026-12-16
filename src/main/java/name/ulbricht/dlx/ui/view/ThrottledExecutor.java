package name.ulbricht.dlx.ui.view;

import static java.util.Objects.requireNonNull;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/// Passes tasks to the UI thread and slows down background threads that produce
/// them faster than the UI thread can run them.
///
/// Without this limit a simulation at full speed would fill the event queue of
/// the UI thread until the memory is exhausted, and user input would never be
/// handled. After every batch of tasks the producer waits until the UI thread
/// has run them and then pauses, so that the UI thread can handle other events.
/// All tasks are run in the order in which they were submitted.
final class ThrottledExecutor implements Executor {

    /// Number of tasks that background threads may submit before they wait.
    static final int BATCH_SIZE = 1000;

    private static final long PAUSE_MILLIS = 10;

    private final Executor uiExecutor;
    private final BooleanSupplier uiThreadCheck;
    private final AtomicInteger submitted = new AtomicInteger();

    /// Creates a new executor.
    ///
    /// @param uiExecutor    runs the tasks on the UI thread, must not be `null`
    /// @param uiThreadCheck tells whether the current thread is the UI thread, which
    ///                      must never wait for itself; must not be `null`
    ThrottledExecutor(final Executor uiExecutor, final BooleanSupplier uiThreadCheck) {
        this.uiExecutor = requireNonNull(uiExecutor);
        this.uiThreadCheck = requireNonNull(uiThreadCheck);
    }

    @Override
    public void execute(final Runnable task) {
        this.uiExecutor.execute(task);

        if (!this.uiThreadCheck.getAsBoolean() && this.submitted.incrementAndGet() % BATCH_SIZE == 0) {
            awaitUiThread();
        }
    }

    private void awaitUiThread() {
        final var done = new CountDownLatch(1);
        this.uiExecutor.execute(done::countDown);
        try {
            done.await();
            Thread.sleep(PAUSE_MILLIS);
        } catch (InterruptedException _) {
            // The producer was stopped: let it find out
            Thread.currentThread().interrupt();
        }
    }
}
