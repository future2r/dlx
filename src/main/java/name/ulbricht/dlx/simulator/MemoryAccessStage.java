package name.ulbricht.dlx.simulator;

import static java.util.Objects.requireNonNull;

import java.util.Objects;

import name.ulbricht.dlx.simulator.ControlSignals.MemoryControl;

/// **MEM** (Memory Access) stage.
///
/// This is the fourth of the five pipeline stages. It interacts with the data
/// memory for load and store instructions; all other instructions pass through
/// without performing any memory operation.
///
/// ## Load instructions
/// When `ctrl.memory().memRead()` is `true`, the stage reads from the address
/// stored in `exMem.aluResult()` (the effective address computed in EX). The
/// memory width and sign/zero-extension behaviour are controlled by
/// `ctrl.memory().memWidth()` and `ctrl.memory().memUnsigned()` respectively.
/// The loaded value is stored in [MemWbLatch#memData()] so that the WB stage can
/// write it to the register file.
///
/// ## Store instructions
/// When `ctrl.memory().memWrite()` is `true`, the stage writes `exMem.rs2Val()`
/// (the store-data value forwarded from EX) to the effective address. No
/// register is modified; `memData` in the output latch is `0` and
/// `ctrl.regWrite()` is `false`.
///
/// ## Non-memory instructions
/// Both `ctrl.memory().memRead()` and `ctrl.memory().memWrite()` are `false`.
/// The stage simply propagates `ctrl`, `aluResult`, and `rd` into the MEM/WB
/// latch. `memData` is `0` and will not be used by WB because `ctrl.memToReg()`
/// is also `false`.
final class MemoryAccessStage {

    /// Private constructor - this class is not instantiable.
    private MemoryAccessStage() {
    }

    /// Performs the memory access (if any) for the instruction in `exMem` and
    /// returns the new MEM/WB latch value.
    ///
    /// @param exMem  the current EX/MEM latch produced by the EX stage
    /// @param memory the simulated data memory
    /// @return the populated [MemWbLatch] latch for the WB stage
    /// @throws IllegalArgumentException if the effective address is outside the
    ///                                  memory bounds
    static MemWbLatch execute(final ExMemLatch exMem, final Memory memory) {
        requireNonNull(exMem, "exMem must not be null");
        requireNonNull(memory, "memory must not be null");

        final var memoryCtrl = exMem.ctrl().memory();
        final var address = exMem.aluResult();

        var memData = 0;
        if (memoryCtrl.memRead()) {
            memData = load(memoryCtrl, address, memory);
        } else if (memoryCtrl.memWrite()) {
            store(memoryCtrl, address, exMem.rs2Val(), memory);
        }

        return new MemWbLatch(exMem.ctrl(), exMem.aluResult(), memData, exMem.rd(), exMem.immediate());
    }

    private static int load(final MemoryControl memoryCtrl, final int address, final Memory memory) {
        final var unsigned = memoryCtrl.memUnsigned();
        return switch (memoryCtrl.memWidth()) {
            case BYTE -> unsigned ? memory.loadByteU(address) : memory.loadByte(address);
            case HALF -> unsigned ? memory.loadHalfWordU(address) : memory.loadHalfWord(address);
            case WORD -> memory.loadWord(address);
        };
    }

    private static void store(final MemoryControl memoryCtrl, final int address, final int value,
            final Memory memory) {
        switch (memoryCtrl.memWidth()) {
            case BYTE -> memory.storeByte(address, value);
            case HALF -> memory.storeHalfWord(address, value);
            case WORD -> memory.storeWord(address, value);
            default -> throw new IllegalStateException(Objects.toString(memoryCtrl.memWidth()));
        }
    }
}
