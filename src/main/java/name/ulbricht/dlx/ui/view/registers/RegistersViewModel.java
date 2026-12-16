package name.ulbricht.dlx.ui.view.registers;

import static java.util.Objects.requireNonNull;

import java.util.Objects;
import java.util.concurrent.Executor;

import javafx.beans.NamedArg;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyListProperty;
import javafx.beans.property.ReadOnlyListWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.util.Subscription;
import name.ulbricht.dlx.simulator.Access;
import name.ulbricht.dlx.simulator.CPU;
import name.ulbricht.dlx.simulator.CycleListener;
import name.ulbricht.dlx.simulator.RegisterAccessListener;
import name.ulbricht.dlx.ui.view.ProcessorUpdates;

/// View model for the registers view.
public final class RegistersViewModel {

    private final Executor uiExecutor;
    private Subscription processorSubscription = Subscription.EMPTY;

    private final ObjectProperty<CPU> processor = new SimpleObjectProperty<>();

    private final ObservableList<RegisterItem> modifiableRegisters = FXCollections.observableArrayList();
    private final ReadOnlyListWrapper<RegisterItem> registers = new ReadOnlyListWrapper<>(FXCollections
            .unmodifiableObservableList(this.modifiableRegisters));

    /// Creates a new registers view model instance.
    ///
    /// @param uiExecutor the executor to use for UI updates, must not be `null`
    public RegistersViewModel(@NamedArg("uiExecutor") final Executor uiExecutor) {
        this.uiExecutor = requireNonNull(uiExecutor);

        this.processor.subscribe((_, newProcessor) -> processorChanged(newProcessor));
    }

    /// {@return a property representing the current processor}
    public ObjectProperty<CPU> processorProperty() {
        return this.processor;
    }

    /// {@return the current processor}
    public CPU getProcessor() {
        return processorProperty().get();
    }

    /// Sets the current processor.
    ///
    /// @param processor the processor to set
    public void setProcessor(final CPU processor) {
        processorProperty().set(processor);
    }

    /// {@return a property representing the list of register items}
    public ReadOnlyListProperty<RegisterItem> registersProperty() {
        return this.registers.getReadOnlyProperty();
    }

    /// {@return the list of register items}
    public ObservableList<RegisterItem> getRegisters() {
        return registersProperty().get();
    }

    private void processorChanged(final CPU newProcessor) {
        this.processorSubscription.unsubscribe();
        this.processorSubscription = Subscription.EMPTY;

        this.modifiableRegisters.clear();

        if (newProcessor != null) {
            // First the listener, then the values: the processor may be running
            final var updates = new ProcessorUpdates(this.uiExecutor);
            final CycleListener cycleListener = cycle -> cycleChanged(cycle, updates);
            final RegisterAccessListener accessListener = access -> updates
                    .execute(() -> updateRegisterAccess(access));
            newProcessor.addCycleListener(cycleListener);
            newProcessor.getRegisters().addAccessListener(accessListener);
            this.processorSubscription = () -> {
                updates.stop();
                newProcessor.removeCycleListener(cycleListener);
                newProcessor.getRegisters().removeAccessListener(accessListener);
            };

            final var registerValues = newProcessor.getRegisters().snapshot();
            for (var i = 0; i < registerValues.length; i++) {
                this.modifiableRegisters.add(new RegisterItem(i, registerValues[i]));
            }
        }
    }

    void updateRegisterAccess(final RegisterAccessListener.RegisterAccess access) {
        final var index = access.index();
        final var item = getRegisters().get(index);
        switch (access.type()) {
            case READ -> item.updateAccess(Access.READ);
            case WRITE -> {
                item.updateValue(access.value());
                item.updateAccess(Access.WRITE);
            }
            default -> throw new IllegalStateException(Objects.toString(access.type()));
        }
    }

    // Called by the thread that runs the processor
    private void cycleChanged(final CycleListener.Cycle cycle, final ProcessorUpdates updates) {
        // Fires before any stage runs — queue the clear so it arrives on the FX
        // thread before this cycle's access-highlight events.
        if (cycle.state() == CycleListener.CycleState.START) {
            updates.execute(this::clearRegisterAccess);
        }
    }

    private void clearRegisterAccess() {
        // Clear access highlights before each processing cycle.
        getRegisters().forEach(RegisterItem::clearAccess);
    }
}
