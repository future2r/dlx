package name.ulbricht.dlx.ui.view.reference;

import java.util.List;

import name.ulbricht.dlx.asm.Instruction;

/// Groups [Instruction] constants into logical categories for the reference
/// view.
public enum InstructionCategory {

    /// Arithmetic operations (register and immediate).
    ARITHMETIC(List.of(
            Instruction.ADD, Instruction.ADDU, Instruction.SUB, Instruction.SUBU,
            Instruction.ADDI, Instruction.ADDUI, Instruction.SUBI, Instruction.SUBUI)),

    /// Bitwise logic operations (register and immediate).
    LOGIC(List.of(
            Instruction.AND, Instruction.OR, Instruction.XOR,
            Instruction.ANDI, Instruction.ORI, Instruction.XORI)),

    /// Shift operations (register and immediate).
    SHIFTS(List.of(
            Instruction.SLL, Instruction.SRL, Instruction.SRA,
            Instruction.SLLI, Instruction.SRLI, Instruction.SRAI)),

    /// Set-if comparison operations (register and immediate).
    COMPARISON(List.of(
            Instruction.SLT, Instruction.SLE, Instruction.SEQ,
            Instruction.SGT, Instruction.SGE, Instruction.SNE,
            Instruction.SLTI, Instruction.SLEI, Instruction.SEQI,
            Instruction.SGTI, Instruction.SGEI, Instruction.SNEI)),

    /// Load, store, and load-high-immediate operations.
    MEMORY(List.of(
            Instruction.LB, Instruction.LH, Instruction.LW,
            Instruction.LBU, Instruction.LHU,
            Instruction.SB, Instruction.SH, Instruction.SW,
            Instruction.LHI)),

    /// Conditional branches and unconditional jumps.
    BRANCHES_AND_JUMPS(List.of(
            Instruction.BEQZ, Instruction.BNEZ,
            Instruction.J, Instruction.JAL,
            Instruction.JR, Instruction.JALR)),

    /// Simulator-specific instructions.
    SPECIAL(List.of(Instruction.TRAP));

    private final List<Instruction> instructions;

    InstructionCategory(final List<Instruction> instructions) {
        this.instructions = instructions;
    }

    /// {@return the instructions belonging to this category}
    public List<Instruction> instructions() {
        return this.instructions;
    }
}
