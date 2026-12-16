package name.ulbricht.dlx.ui.view.main;

import static java.util.Objects.requireNonNull;

import java.util.UUID;
import java.util.concurrent.Executor;

import javafx.beans.NamedArg;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyLongProperty;
import javafx.beans.property.ReadOnlyLongWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.util.Subscription;
import name.ulbricht.dlx.asm.compiler.CompiledProgram;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.service.Services;
import name.ulbricht.dlx.service.TrapHandler;
import name.ulbricht.dlx.simulator.CPU;
import name.ulbricht.dlx.simulator.CycleListener;
import name.ulbricht.dlx.ui.view.ProcessorUpdates;

/// View model for the main application view.
public final class MainViewModel {

    private static final System.Logger LOG = System.getLogger(MainViewModel.class.getName());

    private final ReadOnlyObjectWrapper<CPU> processor = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<UUID> programId = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyLongWrapper cycles = new ReadOnlyLongWrapper();
    private final ReadOnlyIntegerWrapper programCounter = new ReadOnlyIntegerWrapper();
    private final ReadOnlyBooleanWrapper halted = new ReadOnlyBooleanWrapper();

    private final Executor uiExecutor;
    private Subscription processorSubscription = Subscription.EMPTY;
    private final UserPreferences userPreferences;

    /// Creates a new main view model instance.
    ///
    /// @param uiExecutor      the executor to use for UI updates, must not be `null`
    /// @param userPreferences the user preferences, must not be `null`
    public MainViewModel(
            @NamedArg("uiExecutor") final Executor uiExecutor,
            @NamedArg("userPreferences") final UserPreferences userPreferences) {
        this.uiExecutor = requireNonNull(uiExecutor);
        this.userPreferences = requireNonNull(userPreferences);

        this.processor.subscribe((_, newProcessor) -> processorChanged(newProcessor));
        this.processor.set(createProcessor());
    }

    /// {@return a read-only property representing the current processor}
    public ReadOnlyObjectProperty<CPU> processorProperty() {
        return this.processor.getReadOnlyProperty();
    }

    /// {@return the current processor}
    public CPU getProcessor() {
        return processorProperty().get();
    }

    /// {@return a read-only property representing the cycles}
    public ReadOnlyLongProperty cyclesProperty() {
        return this.cycles.getReadOnlyProperty();
    }

    /// {@return the cycles}
    public long getCycles() {
        return cyclesProperty().get();
    }

    /// {@return a read-only property representing the current program counter}
    public ReadOnlyIntegerProperty programCounterProperty() {
        return this.programCounter.getReadOnlyProperty();
    }

    /// {@return the current program counter}
    public int getProgramCounter() {
        return programCounterProperty().get();
    }

    /// {@return a read-only property indicating whether the CPU is halted}
    public ReadOnlyBooleanProperty haltedProperty() {
        return this.halted.getReadOnlyProperty();
    }

    /// {@return whether the CPU is halted}
    public boolean isHalted() {
        return haltedProperty().get();
    }

    private void processorChanged(final CPU newProcessor) {
        this.processorSubscription.unsubscribe();
        this.processorSubscription = Subscription.EMPTY;

        this.programId.set(null);
        this.cycles.set(0);
        this.programCounter.set(0);
        this.halted.set(false);

        if (newProcessor != null) {
            final var updates = new ProcessorUpdates(this.uiExecutor);
            final CycleListener cycleListener = cycle -> cycleChanged(cycle, updates);
            final var trapHandler = new TrapHandler(Services.console());
            newProcessor.addCycleListener(cycleListener);
            newProcessor.addTrapListener(trapHandler);
            this.processorSubscription = () -> {
                updates.stop();
                trapHandler.stop();
                newProcessor.removeCycleListener(cycleListener);
                newProcessor.removeTrapListener(trapHandler);
            };
            this.cycles.set(newProcessor.getCycles());
            this.programCounter.set(newProcessor.getProgramCounter());
            this.halted.set(newProcessor.isHalted());
        }
    }

    /// {@return a read-only property representing the current program ID}
    public ReadOnlyObjectProperty<UUID> programIdProperty() {
        return this.programId.getReadOnlyProperty();
    }

    /// {@return the current program ID}
    public UUID getProgramId() {
        return programIdProperty().get();
    }

    private CPU createProcessor() {
        final var cpu = new CPU(this.userPreferences.getMemorySize().sizeInBytes());
        cpu.setStageDuration(this.userPreferences.getProcessorSpeed().duration());
        return cpu;
    }

    /// Loads a program into the processor and clears the console. A program that does not fit into the
    /// memory is reported in the log, and the processor keeps its current program.
    ///
    /// @param compiledProgram the program to load, must not be `null`
    /// @return whether the program was loaded
    boolean loadProgram(final CompiledProgram compiledProgram) {
        requireNonNull(compiledProgram);

        try {
            this.processor.get().loadProgram(compiledProgram.program());
            this.programId.set(compiledProgram.id());
            Services.console().clear();
            return true;
        } catch (final IllegalArgumentException ex) {
            LOG.log(System.Logger.Level.ERROR, "The program was not loaded: " + ex.getMessage(), ex);
            return false;
        }
    }

    void reset() {
        // A stopped program may still be finishing its last cycle: its output ends with its processor
        this.processor.set(createProcessor());
        Services.console().clear();
    }

    // Called by the thread that runs the processor
    private void cycleChanged(final CycleListener.Cycle cycle, final ProcessorUpdates updates) {
        if (cycle.state() == CycleListener.CycleState.END) {
            updates.execute(() -> handleCycleEnd(cycle));
        }
    }

    private void handleCycleEnd(final CycleListener.Cycle cycle) {
        this.cycles.set(cycle.cycles());
        this.programCounter.set(cycle.programCounter());
        this.halted.set(cycle.halted());
    }
}
