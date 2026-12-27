package name.ulbricht.dlx.simulator;

import static java.util.Objects.requireNonNull;

/// **ID** (Instruction Decode) stage.
///
/// This is the second of the five pipeline stages. It:
///
/// 1. Decodes the raw instruction word from the IF/ID latch into a typed
///    [Instruction] value.
/// 2. Asks the [ControlUnit] to produce the [ControlSignals] for that
///    instruction.
/// 3. Reads the required source-register values from the
///    [Registers][name.ulbricht.dlx.simulator.Registers].
/// 4. Packages everything into an [IdExLatch] latch for the EX stage.
///
/// ## Register read timing
/// WB writes the register file in the first half of a cycle and ID reads it in
/// the second half, so a read already sees the value written back in the same
/// cycle. The RAW hazards that remain (the producer is still in EX or MEM) are
/// handled transparently by the [Forwarding] unit in the EX stage.
/// The only case that cannot be forwarded - a load immediately followed by a
/// dependent instruction - is caught by [HazardDetectionUnit] and causes a stall
/// *before* ID runs for the dependent instruction.
///
/// ## Store instruction operand layout
/// For store instructions (`SB`, `SH`, `SW`) the I-format `rd` bit field is the
/// *data source* register (not a destination). The decode step therefore places
/// `registers[rd]` in `rs2Val` and sets the `rs2` index accordingly, so the
/// forwarding unit can track the register correctly.
///
/// ## NOP / bubble detection
/// An all-zero instruction word (`0x00000000`) is the canonical NOP encoding.
/// The stage short-circuits and returns [IdExLatch#BUBBLE] directly without
/// performing a full decode, avoiding unnecessary table lookups.
final class InstructionDecodeStage {

    /// `JAL` and `JALR` implicitly write the return address to R31.
    private static final int LINK_REGISTER = 31;

    /// Private constructor - this class is not instantiable.
    private InstructionDecodeStage() {
    }

    /// Decodes the instruction in `ifId` and returns the new ID/EX latch value.
    ///
    /// @param ifId the current IF/ID latch produced by the IF stage
    /// @param regs the register file to read source operands from
    /// @return the populated [IdExLatch] latch; [IdExLatch#BUBBLE] for a NOP
    static IdExLatch execute(final IfIdLatch ifId, final Registers regs) {
        requireNonNull(ifId, "ifId must not be null");
        requireNonNull(regs, "regs must not be null");

        if (ifId.instructionWord() == 0) {
            return IdExLatch.BUBBLE;
        }

        final var instr = InstructionDecoder.decode(ifId.instructionWord());
        final var ctrl = ControlUnit.decode(instr);

        return switch (instr) {
            case final RegisterInstruction r -> latchRegister(ifId.pc(), r, ctrl, regs);
            case final ImmediateInstruction i -> latchImmediate(ifId.pc(), i, ctrl, regs);
            case final JumpInstruction j -> latchJump(ifId.pc(), j, ctrl);
        };
    }

    /// R-format: two source registers, one destination, no immediate.
    private static IdExLatch latchRegister(final int pc, final RegisterInstruction r, final ControlSignals ctrl,
            final Registers regs) {
        final var rs1Val = regs.read(r.rs1());
        final var rs2Val = regs.read(r.rs2());
        return new IdExLatch(pc, ctrl, rs1Val, rs2Val, 0, r.rs1(), r.rs2(), r.rd());
    }

    /// I-format: one source register and an immediate; stores also have a data source register.
    private static IdExLatch latchImmediate(final int pc, final ImmediateInstruction i, final ControlSignals ctrl,
            final Registers regs) {
        // Only real source registers are read, as reads are reported to listeners.
        final var rs1Val = readsRs1(i.opcode()) ? regs.read(i.rs1()) : 0;

        // The data source of a store is in the `rd` field. It is passed on as rs2, so that the
        // forwarding unit sees it as a source.
        final var isStore = OperationCode.isStore(i.opcode().code());
        final var rs2 = isStore ? i.rd() : 0;
        final var rs2Val = isStore ? regs.read(rs2) : 0;

        return new IdExLatch(pc, ctrl, rs1Val, rs2Val, extendImmediate(i), i.rs1(), rs2, destinationReg(i, ctrl));
    }

    /// J-format: no source registers; the distance is passed on as the immediate.
    private static IdExLatch latchJump(final int pc, final JumpInstruction j, final ControlSignals ctrl) {
        final var rd = ctrl.flow().jalLink() ? LINK_REGISTER : 0;
        return new IdExLatch(pc, ctrl, 0, 0, j.distance(), 0, 0, rd);
    }

    /// {@return the immediate extended to 32 bits} Logical instructions zero-extend it, all others
    /// sign-extend it.
    private static int extendImmediate(final ImmediateInstruction i) {
        return switch (i.opcode()) {
            case ANDI, ORI, XORI -> i.immediate() & 0xFFFF;
            default -> i.immediate();
        };
    }

    /// {@return whether the I-format instruction has a source register in `rs1`} `LHI`
    /// and `TRAP` only use their immediate.
    private static boolean readsRs1(final OperationCode opcode) {
        return opcode != OperationCode.LHI && opcode != OperationCode.TRAP;
    }

    /// {@return the register an I-format instruction writes, or 0 if it writes none}
    private static int destinationReg(final ImmediateInstruction i, final ControlSignals ctrl) {
        if (!ctrl.regWrite()) {
            return 0;
        }
        return ctrl.flow().jalLink() ? LINK_REGISTER : i.rd();
    }
}
