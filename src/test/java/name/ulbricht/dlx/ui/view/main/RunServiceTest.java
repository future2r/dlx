package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javafx.concurrent.Worker;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.asm.TestPrograms;
import name.ulbricht.dlx.simulator.CPU;
import name.ulbricht.dlx.ui.FxToolkit;

@SuppressWarnings("static-method")
@DisplayName("Run service")
final class RunServiceTest {

    @Test
    @DisplayName("runs the program to its end")
    void runsToTheEnd() throws Exception {
        final var cpu = processor("trap 0");
        assertEquals(Worker.State.SUCCEEDED, run(cpu, false));
        assertTrue(cpu.isHalted());
    }

    @Test
    @DisplayName("executes a single cycle in debug mode")
    void singleCycle() throws Exception {
        final var cpu = processor("trap 0");
        assertEquals(Worker.State.SUCCEEDED, run(cpu, true));
        assertEquals(1, cpu.getCycles());
    }

    @Test
    @DisplayName("a program that fails is reported in the log")
    void failure() throws Exception {
        try (var log = new LogCapture(RunService.class)) {
            assertEquals(Worker.State.FAILED, run(processor("lw r1, -4(r0)\ntrap 0"), false));

            assertEquals(1, log.messages().size());
            assertTrue(log.messages().getFirst().startsWith("SEVERE The program was aborted: "),
                    log.messages()::toString);
        }
    }

    @Test
    @DisplayName("a cancelled program is paused between two cycles and can be continued")
    void cancel() throws Exception {
        final var cpu = processor("loop: beqz r1, loop\ntrap 0");
        final var running = new CountDownLatch(1);
        final var ended = new CountDownLatch(1);
        cpu.addCycleListener(_ -> running.countDown());
        final var service = FxToolkit.call(() -> {
            final var runService = new RunService();
            runService.setExecutor(task -> Thread.ofPlatform().start(() -> {
                task.run();
                ended.countDown();
            }));
            runService.setProcessor(cpu);
            runService.start();
            return runService;
        });
        assertTrue(running.await(10, TimeUnit.SECONDS));

        FxToolkit.run(service::cancel);

        assertTrue(ended.await(10, TimeUnit.SECONDS));
        assertEquals(Worker.State.CANCELLED, FxToolkit.call(service::getState));
        assertFalse(cpu.isHalted());
        final var cycles = cpu.getCycles();
        assertEquals(Worker.State.SUCCEEDED, run(cpu, true));
        assertEquals(cycles + 1, cpu.getCycles());
    }

    private static CPU processor(final String code) {
        final var cpu = new CPU();
        cpu.loadProgram(TestPrograms.compile(".text\n" + code).program());
        return cpu;
    }

    private static Worker.State run(final CPU cpu, final boolean debug) throws Exception {
        final var finished = new CountDownLatch(1);
        final var service = FxToolkit.call(() -> {
            final var runService = new RunService();
            runService.setProcessor(cpu);
            runService.setDebug(debug);
            runService.setOnSucceeded(_ -> finished.countDown());
            runService.setOnFailed(_ -> finished.countDown());
            runService.start();
            return runService;
        });
        assertTrue(finished.await(10, TimeUnit.SECONDS));
        return FxToolkit.call(service::getState);
    }
}
