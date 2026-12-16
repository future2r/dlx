package name.ulbricht.dlx.simulator;

import java.util.ArrayList;
import java.util.List;

import name.ulbricht.dlx.simulator.RegisterAccessListener.RegisterAccess;

/// A bank of 32 general-purpose 32-bit registers.
///
/// ## Register conventions
/// The DLX architecture defines the following register roles:
///
/// | Register(s) | Role |
/// |-------------|------|
/// | R0          | Hardwired zero - always reads as 0; writes are ignored |
/// | R1          | Reserved for the assembler |
/// | R2–R3       | Function return values |
/// | R4–R7       | Function parameters |
/// | R8–R15      | General purpose |
/// | R16–R23     | Register variables |
/// | R24–R25     | General purpose |
/// | R26–R27     | Reserved for the operating system |
/// | R28         | Global pointer |
/// | R29         | Stack pointer |
/// | R30         | Register variable |
/// | R31         | Return address (link register) |
///
/// Only the R0 semantics are enforced here; all other conventions are the
/// responsibility of the programmer or assembler.
final class Registers {

    private static final int NUM_REGISTERS = 32;

    /// The backing storage for the 32 register values.
    private final int[] regs = new int[NUM_REGISTERS];

    /// Listeners for register access events.
    private final List<RegisterAccessListener> accessListeners = new ArrayList<>();

    /// A cached read-only view of this registers, created on demand.
    private ReadOnlyRegisters readOnlyView;

    /// {@return the current 32-bit value of the register at `index`}
    ///
    /// The index is masked to 5 bits (`& 0x1F`) so callers need not guard against
    /// out-of-range values. Register 0 always returns `0`.
    ///
    /// @param index the register number (0–31; higher bits are masked away)
    int read(final int index) {
        final var idx = index & 0x1F;
        final var value = this.regs[idx];

        notifyReadAccess(idx, value);

        return value;
    }

    /// Writes `value` to the register at `index`.
    ///
    /// A write to register 0 is silently discarded to preserve the hardwired-zero
    /// semantics. The index is masked to 5 bits before the write.
    ///
    /// @param index the register number (0–31; higher bits are masked away)
    /// @param value the 32-bit value to store
    void write(final int index, final int value) {
        final var idx = index & 0x1F;
        if (idx != 0) {
            this.regs[idx] = value;

            notifyWriteAccess(idx, value);
        }
    }

    /// Sets all registers to zero. Listeners are notified about the changed ones only.
    void clear() {
        for (var i = 0; i < this.regs.length; i++) {
            if (this.regs[i] != 0) {
                write(i, 0);
            }
        }
    }

    /// {@return the number of registers in this bank}
    int size() {
        return this.regs.length;
    }

    /// {@return a copy of all 32 register values}
    ///
    /// Modifying the array does not affect the registers. Use this method when the
    /// contents need to be displayed or captured at a particular point in time.
    int[] snapshot() {
        return this.regs.clone();
    }

    synchronized void addAccessListener(final RegisterAccessListener listener) {
        this.accessListeners.add(listener);
    }

    synchronized void removeAccessListener(final RegisterAccessListener listener) {
        this.accessListeners.remove(listener);
    }

    private void notifyReadAccess(final int index, final int newValue) {
        notifyAccessListeners(Access.READ, index, newValue);
    }

    private void notifyWriteAccess(final int index, final int newValue) {
        notifyAccessListeners(Access.WRITE, index, newValue);
    }

    private void notifyAccessListeners(final Access access, final int index, final int value) {
        final List<RegisterAccessListener> currentListeners;
        synchronized (this) {
            if (this.accessListeners.isEmpty()) {
                return;
            }
            currentListeners = List.copyOf(this.accessListeners);
        }

        final var event = new RegisterAccess(access, index, value);
        currentListeners.forEach(listener -> listener.registerAccessed(event));
    }

    /// {@return a read-only view of this registers}
    ReadOnlyRegisters asReadOnly() {
        if (this.readOnlyView == null) {
            this.readOnlyView = ReadOnlyRegisters.of(this);
        }
        return this.readOnlyView;
    }
}
