package name.ulbricht.dlx.simulator;

import static java.util.Objects.requireNonNull;

import name.ulbricht.dlx.simulator.ALU.Operation;
import name.ulbricht.dlx.simulator.ControlSignals.AluControl;
import name.ulbricht.dlx.simulator.ControlSignals.FlowControl;
import name.ulbricht.dlx.simulator.ControlSignals.MemWidth;
import name.ulbricht.dlx.simulator.ControlSignals.MemoryControl;

/// Translates a decoded [Instruction] into the [ControlSignals] that govern the
/// rest of its journey through the pipeline.
///
/// This is the hardware equivalent of the DLX control unit ROM / PLA. The class
/// is purely functional - no state, no instantiation.
final class ControlUnit {

    /// Private constructor - this class is not instantiable.
    private ControlUnit() {
    }

    /// Produces the [ControlSignals] for the given decoded instruction.
    ///
    /// @param instr the decoded instruction (must not be `null`)
    /// @return the corresponding control-signal set; never `null`
    /// @throws IllegalArgumentException if the instruction carries an opcode or
    ///                                  function code that has no mapping
    static ControlSignals decode(final Instruction instr) {
        requireNonNull(instr, "instr must not be null");

        return switch (instr) {
            case final RegisterInstruction r -> decodeR(r.func());
            case final ImmediateInstruction i -> decodeI(i.opcode());
            case final JumpInstruction j -> decodeJ(j.opcode());
        };
    }

    /// Maps an R-format function code to its control signals.
    ///
    /// All R-format instructions except NOP write to a destination register and use
    /// two register operands.
    ///
    /// @param func the R-format function code
    /// @return the corresponding control signals
    private static ControlSignals decodeR(final FunctionCode func) {
        // NOP must not trigger a register write.
        if (func == FunctionCode.NOP) {
            return ControlSignals.NOP;
        }

        final var operation = switch (func) {
            case ADD -> Operation.ADD;
            case ADDU -> Operation.ADDU;
            case SUB -> Operation.SUB;
            case SUBU -> Operation.SUBU;
            case AND -> Operation.AND;
            case OR -> Operation.OR;
            case XOR -> Operation.XOR;
            case SLL -> Operation.SLL;
            case SRL -> Operation.SRL;
            case SRA -> Operation.SRA;
            case SEQ -> Operation.SEQ;
            case SNE -> Operation.SNE;
            case SLT -> Operation.SLT;
            case SGT -> Operation.SGT;
            case SLE -> Operation.SLE;
            case SGE -> Operation.SGE;
            default -> throw new IllegalStateException("Unhandled func: " + func);
        };

        return writeAluResult(AluControl.registerOperand(operation));
    }

    /// Maps an I-format opcode to its control signals.
    ///
    /// This covers arithmetic/logic immediates, shifts, set-if immediates, LHI,
    /// loads, stores, branches, jump-register instructions, and trap.
    ///
    /// @param opcode an I-format opcode (not SPECIAL, J, or JAL)
    /// @return the corresponding control signals
    private static ControlSignals decodeI(final OperationCode opcode) {
        return switch (opcode) {

            // Arithmetic
            case ADDI -> immediate(Operation.ADD);
            case ADDUI -> immediate(Operation.ADDU);
            case SUBI -> immediate(Operation.SUB);
            case SUBUI -> immediate(Operation.SUBU);

            // Logic
            case ANDI -> immediate(Operation.AND);
            case ORI -> immediate(Operation.OR);
            case XORI -> immediate(Operation.XOR);

            // Shift
            case SLLI -> immediate(Operation.SLL);
            case SRLI -> immediate(Operation.SRL);
            case SRAI -> immediate(Operation.SRA);

            // Set-if
            case SEQI -> immediate(Operation.SEQ);
            case SNEI -> immediate(Operation.SNE);
            case SLTI -> immediate(Operation.SLT);
            case SGTI -> immediate(Operation.SGT);
            case SLEI -> immediate(Operation.SLE);
            case SGEI -> immediate(Operation.SGE);

            case LHI -> writeAluResult(AluControl.highImmediate());

            // Memory access
            case LB -> load(MemoryControl.loadSigned(MemWidth.BYTE));
            case LH -> load(MemoryControl.loadSigned(MemWidth.HALF));
            case LW -> load(MemoryControl.loadSigned(MemWidth.WORD));
            case LBU -> load(MemoryControl.loadUnsigned(MemWidth.BYTE));
            case LHU -> load(MemoryControl.loadUnsigned(MemWidth.HALF));
            case SB -> store(MemWidth.BYTE);
            case SH -> store(MemWidth.HALF);
            case SW -> store(MemWidth.WORD);

            // Control flow
            case BEQZ -> changeFlow(FlowControl.branchIfZero());
            case BNEZ -> changeFlow(FlowControl.branchIfNotZero());
            case JR -> changeFlow(FlowControl.jumpRegister());
            case JALR -> changeFlow(FlowControl.jumpAndLinkRegister());

            case TRAP -> trap();

            default -> throw new IllegalArgumentException("Unexpected I-format opcode: " + opcode);
        };
    }

    /// Maps a J-format opcode to its control signals.
    ///
    /// @param opcode either [OperationCode#J] or [OperationCode#JAL]
    /// @return the corresponding control signals
    private static ControlSignals decodeJ(final OperationCode opcode) {
        return switch (opcode) {
            case J -> changeFlow(FlowControl.jumpRelative());
            case JAL -> changeFlow(FlowControl.jumpAndLink());
            default -> throw new IllegalArgumentException("Unexpected J-format opcode: " + opcode);
        };
    }

    private static ControlSignals immediate(final Operation operation) {
        return writeAluResult(AluControl.immediateOperand(operation));
    }

    /// Builds signals for an instruction that writes the ALU result to a register.
    private static ControlSignals writeAluResult(final AluControl alu) {
        return new ControlSignals(true, false, FlowControl.NONE, alu, MemoryControl.NONE, false);
    }

    /// Builds signals for a load. The ALU computes the effective address rs1 + imm.
    private static ControlSignals load(final MemoryControl memory) {
        final var address = AluControl.immediateOperand(Operation.ADD);
        return new ControlSignals(true, true, FlowControl.NONE, address, memory, false);
    }

    /// Builds signals for a store. The ALU computes the effective address rs1 + imm.
    private static ControlSignals store(final MemWidth width) {
        final var address = AluControl.immediateOperand(Operation.ADD);
        return new ControlSignals(false, false, FlowControl.NONE, address, MemoryControl.store(width), false);
    }

    /// Builds signals for a branch or jump. Only a linking jump writes a register, which is R31.
    private static ControlSignals changeFlow(final FlowControl flow) {
        return new ControlSignals(flow.jalLink(), false, flow, AluControl.DEFAULT, MemoryControl.NONE, false);
    }

    private static ControlSignals trap() {
        return new ControlSignals(false, false, FlowControl.NONE, AluControl.DEFAULT, MemoryControl.NONE, true);
    }
}
