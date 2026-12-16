package name.ulbricht.dlx.ui.view.memory;

import static java.util.Objects.requireNonNull;

import java.util.Arrays;
import java.util.concurrent.Executor;

import javafx.beans.NamedArg;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyListProperty;
import javafx.beans.property.ReadOnlyListWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.util.Subscription;
import name.ulbricht.dlx.simulator.Access;
import name.ulbricht.dlx.simulator.CPU;
import name.ulbricht.dlx.simulator.CycleListener;
import name.ulbricht.dlx.simulator.MemoryAccessListener;
import name.ulbricht.dlx.ui.view.ProcessorUpdates;

/// View model for the memory hex viewer.
public final class MemoryViewModel {

    private final Executor uiExecutor;
    private Subscription processorSubscription = Subscription.EMPTY;

    private final ObjectProperty<CPU> processor = new SimpleObjectProperty<>();

    private final ObservableList<MemoryRow> modifiableRows = FXCollections.observableArrayList();
    private final ReadOnlyListWrapper<MemoryRow> rows = new ReadOnlyListWrapper<>(
            FXCollections.unmodifiableObservableList(this.modifiableRows));

    private final ReadOnlyBooleanWrapper refreshFlag = new ReadOnlyBooleanWrapper();

    /// Shadow copy of the memory contents, updated only on the FX thread.
    private byte[] shadow = new byte[0];

    /// Per-byte access state, updated only on the FX thread.
    private Access[] accessState = new Access[0];

    /// Creates a new memory view model instance.
    ///
    /// @param uiExecutor the executor to use for UI updates, must not be `null`
    public MemoryViewModel(@NamedArg("uiExecutor") final Executor uiExecutor) {
        this.uiExecutor = requireNonNull(uiExecutor);

        this.processor.subscribe((_, newProcessor) -> processorChanged(newProcessor));
    }

    // -------------------------------------------------------------------------
    // Properties
    // -------------------------------------------------------------------------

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

    /// {@return a property representing the list of memory rows}
    public ReadOnlyListProperty<MemoryRow> rowsProperty() {
        return this.rows.getReadOnlyProperty();
    }

    /// {@return the list of memory rows}
    public ObservableList<MemoryRow> getRows() {
        return rowsProperty().get();
    }

    /// A boolean that toggles every time visible cells need to be repainted. The
    /// Controller should listen to this property and call `tableView.refresh()`
    /// whenever it changes.
    ///
    /// @return a read-only property that toggles on each data change
    public ReadOnlyBooleanProperty refreshFlagProperty() {
        return this.refreshFlag.getReadOnlyProperty();
    }

    /// {@return the current value of the refresh flag}
    public boolean getRefreshFlag() {
        return refreshFlagProperty().get();
    }

    /// Toggles the refresh flag, signalling the View that visible cells
    /// need repainting.
    private void signalRefresh() {
        this.refreshFlag.set(!this.refreshFlag.get());
    }

    private void processorChanged(final CPU newProcessor) {
        this.processorSubscription.unsubscribe();
        this.processorSubscription = Subscription.EMPTY;

        this.modifiableRows.clear();

        if (newProcessor != null) {
            // First the listener, then the values: the processor may be running
            final var updates = new ProcessorUpdates(this.uiExecutor);
            final CycleListener cycleListener = cycle -> cycleChanged(cycle, updates);
            final MemoryAccessListener accessListener = access -> updates.execute(() -> updateMemoryAccess(access));
            newProcessor.addCycleListener(cycleListener);
            newProcessor.getMemory().addAccessListener(accessListener);
            this.processorSubscription = () -> {
                updates.stop();
                newProcessor.removeCycleListener(cycleListener);
                newProcessor.getMemory().removeAccessListener(accessListener);
            };

            final var memSize = newProcessor.getMemory().size();
            this.shadow = newProcessor.getMemory().snapshot();
            this.accessState = new Access[memSize];

            // Create one MemoryRow per 16-byte line.
            final var rowCount = (memSize + MemoryRow.BYTES_PER_ROW - 1) / MemoryRow.BYTES_PER_ROW;
            for (var i = 0; i < rowCount; i++) {
                this.modifiableRows.add(new MemoryRow(i * MemoryRow.BYTES_PER_ROW, this.shadow, this.accessState));
            }
        } else {
            this.shadow = new byte[0];
            this.accessState = new Access[0];
        }
    }

    void updateMemoryAccess(final MemoryAccessListener.MemoryAccess access) {
        final var addr = access.address();
        final var bytes = access.value();
        final var type = access.type();

        // Update the shadow byte array and access state.
        for (var i = 0; i < bytes.length; i++) {
            final var byteAddr = addr + i;
            if (byteAddr >= this.shadow.length) {
                break;
            }
            if (type == Access.WRITE) {
                this.shadow[byteAddr] = bytes[i];
            }
            this.accessState[byteAddr] = type;
        }

        // Signal the View that visible cells need repainting.
        signalRefresh();
    }

    // Called by the thread that runs the processor
    private void cycleChanged(final CycleListener.Cycle cycle, final ProcessorUpdates updates) {
        // Fires before any stage runs — queue the clear so it arrives on the FX
        // thread before this cycle's access-highlight events.
        if (cycle.state() == CycleListener.CycleState.START) {
            updates.execute(this::clearMemoryAccess);
        }
    }

    /// Clears all per-byte access highlights without changing the shadow data.
    /// Called before each simulation cycle to reset the previous cycle's highlights.
    private void clearMemoryAccess() {
        Arrays.fill(this.accessState, null);
        signalRefresh();
    }
}
