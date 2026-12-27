package name.ulbricht.dlx.simulator;

import static java.util.Objects.requireNonNull;

/// **EX** (Execute) stage.
///
/// This is the third of the five pipeline stages and the most complex one. It
/// performs four tasks in a single cycle:
///
/// 1. **Forwarding** - resolves RAW data hazards by substituting stale
///    register-file values with fresh results from the EX/MEM or MEM/WB latches
///    (see [Forwarding]).
/// 2. **ALU input selection** - chooses between the (possibly forwarded)
///    register value and the sign-extended immediate as the second ALU operand.
/// 3. **ALU execution** - computes the arithmetic, logical, address, or
///    comparison result (see [ALU]).
/// 4. **Branch / jump resolution** - evaluates branch conditions and computes
///    jump targets; if a redirect is needed the method signals the CPU via
///    [ExecuteResult#pcRedirect()].
///
/// ## Branch target convention
/// All offsets are treated as **signed byte offsets** added to `PC + 4` (the
/// address of the instruction following the branch or jump), where `PC` is the
/// address of the branch/jump instruction stored in [IdExLatch#pc()]:
///
/// | Instruction | Target |
/// |-------------|--------|
/// | BEQZ / BNEZ | `PC + 4 + sign_extend(imm16)` |
/// | J / JAL     | `PC + 4 + sign_extend(dist26)` |
/// | JR / JALR   | `rs1` (register value) |
///
/// ## JAL / JALR link address
/// For JAL and JALR the ALU result written to R31 is `PC + 4` - the address of
/// the instruction that follows the jump - not the jump target. This value is
/// computed here and passed on in [ExMemLatch#aluResult()].
final class ExecuteStage {

    /// Private constructor - this class is not instantiable.
    private ExecuteStage() {
    }

    /// Executes the instruction in `idEx` and returns the EX stage output.
    ///
    /// The `exMem` and `memWb` parameters are the **current** (pre-commit) latch
    /// values, used as forwarding sources.
    ///
    /// @param idEx  the ID/EX latch for the instruction being executed
    /// @param exMem the current EX/MEM latch (EX/MEM forwarding source)
    /// @param memWb the current MEM/WB latch (MEM/WB forwarding source)
    /// @param alu   the ALU instance to invoke
    /// @return the EX stage output including the new EX/MEM latch value and an
    ///         optional PC redirect
    static ExecuteResult execute(
            final IdExLatch idEx,
            final ExMemLatch exMem,
            final MemWbLatch memWb,
            final ALU alu) {

        requireNonNull(idEx, "idEx must not be null");
        requireNonNull(exMem, "exMem must not be null");
        requireNonNull(memWb, "memWb must not be null");
        requireNonNull(alu, "alu must not be null");

        final var rs1Val = resolve(Forwarding.select(idEx.rs1(), exMem, memWb), idEx.rs1Val(), exMem, memWb);
        final var rs2Val = resolve(Forwarding.select(idEx.rs2(), exMem, memWb), idEx.rs2Val(), exMem, memWb);

        final var ctrl = idEx.ctrl();
        final var aluResult = alu.execute(ctrl.alu().aluOp(), rs1Val, selectOperandB(idEx, rs2Val)).value();
        final var result = ctrl.flow().jalLink() ? idEx.pc() + 4 : aluResult;

        // rs2Val is what a store writes to the memory in the MEM stage.
        final var newExMem = new ExMemLatch(ctrl, result, rs2Val, idEx.rd(), idEx.immediate());
        if (redirectsPc(ctrl.flow(), rs1Val)) {
            return new ExecuteResult(newExMem, true, targetAddress(idEx, rs1Val));
        }
        return new ExecuteResult(newExMem, false, 0);
    }

    /// {@return the second ALU operand: the immediate, for `LHI` shifted left by 16 bits, or the value of rs2}
    private static int selectOperandB(final IdExLatch idEx, final int rs2Val) {
        final var aluCtrl = idEx.ctrl().alu();
        if (!aluCtrl.aluSrc()) {
            return rs2Val;
        }
        return aluCtrl.loadHighImm() ? idEx.immediate() << 16 : idEx.immediate();
    }

    /// {@return whether the instruction is a jump or a branch whose condition is true}
    private static boolean redirectsPc(final ControlSignals.FlowControl flow, final int rs1Val) {
        if (flow.branch()) {
            return flow.branchNotZero() ? rs1Val != 0 : rs1Val == 0;
        }
        return flow.jump();
    }

    private static int targetAddress(final IdExLatch idEx, final int rs1Val) {
        return idEx.ctrl().flow().jumpReg() ? rs1Val : idEx.pc() + 4 + idEx.immediate();
    }

    /// Resolves the actual operand value for one ALU input based on the forwarding
    /// selector produced by the [Forwarding] unit.
    ///
    /// - [Forwarding.Forward#NONE]: use the register-file value read in ID.
    /// - [Forwarding.Forward#FROM_EX_MEM]: use the ALU result from the EX/MEM latch.
    /// - [Forwarding.Forward#FROM_MEM_WB]: use the write-back value from the MEM/WB
    ///   latch. For a load instruction this is `memData`; for all others it is
    ///   `aluResult`.
    ///
    /// @param sel    the forwarding decision for this operand
    /// @param regVal the stale register-file value from ID (used when no forwarding
    ///               is needed)
    /// @param exMem  the current EX/MEM latch
    /// @param memWb  the current MEM/WB latch
    /// @return the resolved operand value
    private static int resolve(
            final Forwarding.Forward sel,
            final int regVal,
            final ExMemLatch exMem,
            final MemWbLatch memWb) {
        return switch (sel) {
            case NONE -> regVal;
            case FROM_EX_MEM -> exMem.aluResult();
            case FROM_MEM_WB -> memWb.ctrl().memToReg() ? memWb.memData() : memWb.aluResult();
        };
    }
}
