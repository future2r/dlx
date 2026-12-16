package name.ulbricht.dlx.ui.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Processor updates")
final class ProcessorUpdatesTest {

    private final Queue<Runnable> uiQueue = new ArrayDeque<>();
    private final List<String> applied = new ArrayList<>();
    private ProcessorUpdates updates;

    @BeforeEach
    void setUp() {
        this.updates = new ProcessorUpdates(this.uiQueue::add);
    }

    @Test
    @DisplayName("null uiExecutor is rejected")
    void nullUiExecutorRejected() {
        assertThrows(NullPointerException.class, () -> new ProcessorUpdates(null));
    }

    @Test
    @DisplayName("updates run on the UI thread in their order")
    void updatesRunInOrder() {
        this.updates.execute(() -> this.applied.add("first"));
        this.updates.execute(() -> this.applied.add("second"));
        assertEquals(List.of(), this.applied);

        runUiQueue();

        assertEquals(List.of("first", "second"), this.applied);
    }

    @Test
    @DisplayName("neither waiting nor new updates are applied after the stop")
    void stop() {
        this.updates.execute(() -> this.applied.add("waiting"));
        this.updates.stop();
        this.updates.execute(() -> this.applied.add("new"));

        runUiQueue();

        assertEquals(List.of(), this.applied);
    }

    private void runUiQueue() {
        while (!this.uiQueue.isEmpty()) {
            this.uiQueue.remove().run();
        }
    }
}
