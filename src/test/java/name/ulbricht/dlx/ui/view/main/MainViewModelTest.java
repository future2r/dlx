package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.asm.TestPrograms;
import name.ulbricht.dlx.asm.compiler.CompiledProgram;
import name.ulbricht.dlx.config.InMemoryPreferencesFactory;
import name.ulbricht.dlx.config.ProcessorSpeed;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.service.Services;

@DisplayName("Main view model")
final class MainViewModelTest {

    private final Queue<Runnable> uiQueue = new ArrayDeque<>();
    private MainViewModel viewModel;

    @BeforeEach
    void setUp() {
        InMemoryPreferencesFactory.reset();
        final var preferences = new UserPreferences();
        preferences.putProcessorSpeed(ProcessorSpeed.OFF);
        this.viewModel = new MainViewModel(this.uiQueue::add, preferences);
    }

    @Test
    @DisplayName("shows the state of the processor after every cycle and that it is halted at the end")
    void showsState() throws InterruptedException {
        final var program = TestPrograms.compile(".text\ntrap 0");
        this.viewModel.loadProgram(program);
        this.viewModel.getProcessor().step();
        runUiQueue();

        assertEquals(program.id(), this.viewModel.getProgramId());
        assertEquals(1, this.viewModel.getCycles());
        assertEquals(4, this.viewModel.getProgramCounter());
        assertFalse(this.viewModel.isHalted());

        this.viewModel.getProcessor().run();
        runUiQueue();

        assertEquals(4, this.viewModel.getCycles());
        assertTrue(this.viewModel.isHalted());
    }

    @Test
    @DisplayName("a program that does not fit into the memory is reported and the current one is kept")
    void tooLargeProgram() {
        final var program = TestPrograms.compile(".text\ntrap 0");
        this.viewModel.loadProgram(program);

        final var tooLarge = new byte[this.viewModel.getProcessor().getMemory().size() + 1];
        try (var log = new LogCapture(MainViewModel.class)) {
            this.viewModel.loadProgram(new CompiledProgram(UUID.randomUUID(), tooLarge, List.of()));

            assertEquals(1, log.messages().size());
            assertTrue(log.messages().getFirst().startsWith("SEVERE The program was not loaded: "),
                    log.messages()::toString);
        }
        assertEquals(program.id(), this.viewModel.getProgramId());
    }

    @Test
    @DisplayName("loading a program clears the console, but a rejected one does not")
    void clearsConsole() {
        Services.console().append("old");

        this.viewModel.loadProgram(new CompiledProgram(UUID.randomUUID(), new byte[1 << 20], List.of()));
        assertEquals("old", Services.console().snapshot());

        this.viewModel.loadProgram(TestPrograms.compile(".text\ntrap 0"));
        assertEquals("", Services.console().snapshot());
    }

    @Test
    @DisplayName("a reset creates a new processor and drops the waiting updates of the old one")
    void reset() throws InterruptedException {
        this.viewModel.loadProgram(TestPrograms.compile(".text\ntrap 0"));
        final var oldProcessor = this.viewModel.getProcessor();
        oldProcessor.run();

        this.viewModel.reset();
        runUiQueue();

        assertNotSame(oldProcessor, this.viewModel.getProcessor());
        assertNull(this.viewModel.getProgramId());
        assertEquals(0, this.viewModel.getCycles());
        assertFalse(this.viewModel.isHalted());
    }

    @Test
    @DisplayName("a trap that is still being handled during a reset prints nothing")
    void resetDuringTrap() throws InterruptedException {
        this.viewModel.loadProgram(TestPrograms.compile(".text\ntrap 1\ntrap 0"));
        final var processor = this.viewModel.getProcessor();
        processor.getRegisters().addAccessListener(access -> {
            // Only the trap handler reads R4
            if (access.index() == 4) {
                this.viewModel.reset();
            }
        });

        processor.run();

        assertNotSame(processor, this.viewModel.getProcessor());
        assertEquals("", Services.console().snapshot());
    }

    private void runUiQueue() {
        while (!this.uiQueue.isEmpty()) {
            this.uiQueue.remove().run();
        }
    }
}
