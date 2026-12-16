package name.ulbricht.dlx.ui.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@DisplayName("Throttled executor")
@Timeout(30)
final class ThrottledExecutorTest {

    private static final int TASK_COUNT = 2 * ThrottledExecutor.BATCH_SIZE + 1;

    private final BlockingQueue<Runnable> uiQueue = new LinkedBlockingQueue<>();
    private final List<Integer> executed = new ArrayList<>();

    @Test
    @DisplayName("a background thread waits after every batch until the UI thread has run it")
    void backgroundThreadWaits() throws InterruptedException {
        final var executor = new ThrottledExecutor(this.uiQueue::add, () -> false);
        final var producer = Thread.ofVirtual().start(() -> submitTasks(executor));

        // The producer stops after one batch and the task that wakes it up again
        while (producer.getState() != Thread.State.WAITING) {
            Thread.sleep(1);
        }
        assertEquals(ThrottledExecutor.BATCH_SIZE + 1, this.uiQueue.size());

        while (this.executed.size() < TASK_COUNT) {
            this.uiQueue.take().run();
        }
        assertTrue(producer.join(Duration.ofSeconds(10)));
        for (var i = 0; i < TASK_COUNT; i++) {
            assertEquals(i, this.executed.get(i).intValue());
        }
    }

    @Test
    @DisplayName("the UI thread never waits for itself")
    void uiThreadDoesNotWait() {
        submitTasks(new ThrottledExecutor(this.uiQueue::add, () -> true));
        assertEquals(TASK_COUNT, this.uiQueue.size());
    }

    @Test
    @DisplayName("an interrupted background thread stops waiting and stays interrupted")
    void interruptedThread() throws InterruptedException {
        final var interrupted = new AtomicBoolean();
        final var executor = new ThrottledExecutor(this.uiQueue::add, () -> false);
        final var producer = Thread.ofVirtual().start(() -> {
            submitTasks(executor);
            interrupted.set(Thread.currentThread().isInterrupted());
        });

        producer.interrupt();
        producer.join(TimeUnit.SECONDS.toMillis(10));

        assertFalse(producer.isAlive());
        assertTrue(interrupted.get());
    }

    private void submitTasks(final ThrottledExecutor executor) {
        for (var i = 0; i < TASK_COUNT; i++) {
            final var number = Integer.valueOf(i);
            executor.execute(() -> this.executed.add(number));
        }
    }
}
