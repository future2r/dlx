package name.ulbricht.dlx.asm.compiler;

import static java.util.Objects.requireNonNull;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import name.ulbricht.dlx.asm.Diagnostic;
import name.ulbricht.dlx.asm.Instruction;
import name.ulbricht.dlx.asm.parser.ImmediateOperand;
import name.ulbricht.dlx.asm.parser.LabelDefinition;
import name.ulbricht.dlx.asm.parser.LabelImmediateOperand;
import name.ulbricht.dlx.asm.parser.LabelMemoryOperand;
import name.ulbricht.dlx.asm.parser.LabelOperand;
import name.ulbricht.dlx.asm.parser.MemoryOperand;
import name.ulbricht.dlx.asm.parser.ParsedDataDeclaration;
import name.ulbricht.dlx.asm.parser.ParsedElement;
import name.ulbricht.dlx.asm.parser.ParsedInstruction;
import name.ulbricht.dlx.asm.parser.ParsedProgram;
import name.ulbricht.dlx.asm.parser.RegisterOperand;
import name.ulbricht.dlx.simulator.FunctionCode;
import name.ulbricht.dlx.simulator.OperationCode;
import name.ulbricht.dlx.util.TextPosition;

/// DLX assembler compiler.
///
/// Translates a [ParsedProgram] into a flat byte array that can be loaded into
/// the CPU. The compiler uses a two-pass approach: pass 1 collects labels and
/// computes section sizes, pass 2 emits the binary.
///
/// Numbers that do not fit into their field are truncated and reported as a
/// warning. A field accepts signed and unsigned values, so both `-1` and
/// `0xFFFF` fit into 16 bits. Most instructions extend the sign of their field, so a
/// decimal number or the address of a label above 32767 is reported as well, except for
/// `lhi`, `ori`, `andi`, `xori` and `trap`, whose field has no sign.
public final class Compiler {

    /// A resolved memory operand.
    private record MemoryAddress(int offset, int baseReg) {
    }

    /// The instructions whose field has no sign. They can work with the upper or the lower
    /// half of an address.
    private static final Set<String> UNSIGNED_FIELD_INSTRUCTIONS = Set.of(Instruction.LHI.mnemonic(),
            Instruction.ORI.mnemonic(), Instruction.ANDI.mnemonic(), Instruction.XORI.mnemonic(),
            Instruction.TRAP.mnemonic());

    private static final System.Logger LOG = System.getLogger(Compiler.class.getName());

    /// The largest program in bytes: the distance a jump can reach.
    private static final int MAX_PROGRAM_SIZE = 1 << 25;

    private final List<Diagnostic> diagnostics = new ArrayList<>();
    private final Map<String, Integer> symbols = new LinkedHashMap<>();

    /// Creates a new instance.
    public Compiler() {
    }

    /// Compiles the given parsed program into a compiled program.
    ///
    /// @param parsed the parsed program to compile
    /// @return the compiled program
    public CompiledProgram compile(final ParsedProgram parsed) {
        requireNonNull(parsed);

        LOG.log(System.Logger.Level.INFO, "Starting compilation of program " + parsed.id() + ".");

        final var program = encodeCode(parsed);

        if (hasErrors()) {
            final var errorCount = this.diagnostics.stream()
                    .filter(d -> d.severity() == Diagnostic.Severity.ERROR).count();
            LOG.log(System.Logger.Level.ERROR, "Compilation of program " + parsed.id()
                    + " failed with " + errorCount + " error(s); no program produced.");
            return new CompiledProgram(parsed.id(), new byte[0], this.diagnostics);
        }

        var dataOffset = parsed.code().size() * 4;
        for (final var decl : parsed.data()) {
            dataOffset = emitData(program, dataOffset, decl);
        }

        LOG.log(System.Logger.Level.INFO,
                "Compilation of program " + parsed.id() + " completed successfully.");
        return new CompiledProgram(parsed.id(), program, this.diagnostics);
    }

    /// Looks for the problems that compiling a program would report, without a message in the log.
    ///
    /// @param parsed the parsed program to check
    /// @return the problems
    public List<Diagnostic> check(final ParsedProgram parsed) {
        requireNonNull(parsed);

        encodeCode(parsed);
        return List.copyOf(this.diagnostics);
    }

    /// Finds all problems and encodes the instructions.
    ///
    /// @return the program, in which only the data is missing
    private byte[] encodeCode(final ParsedProgram parsed) {
        this.diagnostics.clear();
        this.symbols.clear();

        // The size of the program and all labels must be known before the first instruction is encoded
        final var program = new byte[collectLabels(parsed)];

        var address = 0;
        for (final var instr : parsed.code()) {
            emitWord(program, address, encodeInstruction(instr, address));
            address += 4;
        }

        return program;
    }

    /// Determines the addresses of all labels. The code starts at 0, and the data follows it.
    ///
    /// @return the size of the program in bytes
    private int collectLabels(final ParsedProgram parsed) {
        var address = 0;
        for (final var instr : parsed.code()) {
            registerLabel(instr.label(), address);
            address += 4;
        }
        for (final var decl : parsed.data()) {
            registerLabel(decl.label(), address);
            address = advanceDataAddress(address, decl);
        }
        return address;
    }

    private void registerLabel(final LabelDefinition label, final int address) {
        if (label != null && this.symbols.putIfAbsent(label.name(), Integer.valueOf(address)) != null) {
            addDiagnostic(Diagnostic.Severity.ERROR, "Duplicate label '" + label.name() + "'", label.sourceId(),
                    label.pos());
        }
    }

    /// Returns the address after the given declaration and reports invalid values.
    /// A declaration with an error does not advance the address.
    private int advanceDataAddress(final int address, final ParsedDataDeclaration decl) {
        return switch (decl.directive()) {
            case "word" -> address + 4 * decl.values().size();
            case "half" -> {
                checkRanges(decl, 16);
                yield address + 2 * decl.values().size();
            }
            case "byte" -> {
                checkRanges(decl, 8);
                yield address + decl.values().size();
            }
            case "ascii" -> address + stringValue(decl).getBytes(StandardCharsets.UTF_8).length;
            case "asciiz" -> address + stringValue(decl).getBytes(StandardCharsets.UTF_8).length + 1;
            case "space" -> {
                final var n = intValue(decl, 0);
                if (n < 0 || n > MAX_PROGRAM_SIZE - address) {
                    addError("Invalid size of .space: " + n, decl, decl.valuePositions().getFirst());
                    yield address;
                }
                yield address + n;
            }
            case "align" -> {
                final var n = intValue(decl, 0);
                if (n < 0 || n > 8) {
                    addError("Alignment exponent must be between 0 and 8, got " + n, decl,
                            decl.valuePositions().getFirst());
                    yield address;
                }
                yield align(address, n);
            }
            default -> {
                addError("Unknown directive '." + decl.directive() + "'", decl);
                yield address;
            }
        };
    }

    /// Rounds an address up to the next multiple of 2^exponent.
    private static int align(final int address, final int exponent) {
        final var alignment = 1 << exponent;
        return (address + alignment - 1) & -alignment;
    }

    /// Writes a declaration that was checked by [#advanceDataAddress] and returns
    /// the offset after it.
    private static int emitData(final byte[] program, final int startOffset, final ParsedDataDeclaration decl) {
        var offset = startOffset;

        switch (decl.directive()) {
            case "word" -> {
                for (final var val : decl.values()) {
                    emitWord(program, offset, ((Integer) val).intValue());
                    offset += 4;
                }
            }
            case "half" -> {
                for (final var val : decl.values()) {
                    emitHalf(program, offset, ((Integer) val).intValue());
                    offset += 2;
                }
            }
            case "byte" -> {
                for (final var val : decl.values()) {
                    program[offset++] = (byte) ((Integer) val).intValue();
                }
            }
            // The terminator, the space and the padding are already zero-initialised
            case "ascii", "asciiz" -> {
                final var bytes = stringValue(decl).getBytes(StandardCharsets.UTF_8);
                System.arraycopy(bytes, 0, program, offset, bytes.length);
                offset += bytes.length + ("asciiz".equals(decl.directive()) ? 1 : 0);
            }
            case "space" -> offset += intValue(decl, 0);
            case "align" -> offset = align(offset, intValue(decl, 0));
            default -> throw new IllegalStateException("Unchecked directive: " + decl.directive());
        }
        return offset;
    }

    private int encodeInstruction(final ParsedInstruction instr, final int addr) {
        final var def = Instruction.fromMnemonic(instr.opcode()).orElse(null);
        if (def == null) {
            addError("Unknown instruction '" + instr.opcode() + "'", instr);
            return 0;
        }
        return switch (def.format()) {
            case R -> encodeRFormat(instr, def.functionCode());
            case I_ARITH -> encodeIArith(instr, def.operationCode());
            case LOAD -> encodeILoad(instr, def.operationCode());
            case STORE -> encodeIStore(instr, def.operationCode());
            case RD_IMM -> encodeILhi(instr);
            case RS_LABEL -> encodeIBranch(instr, def.operationCode(), addr);
            case LABEL -> encodeJFormat(instr, def.operationCode(), addr);
            case RS -> encodeIJumpReg(instr, def.operationCode());
            case IMM -> encodeTrap(instr);
        };
    }

    private int encodeRFormat(final ParsedInstruction instr, final FunctionCode func) {
        if (!checkOperandCount(instr, 3)) {
            return 0;
        }
        final var rd = expectRegister(instr, 0);
        final var rs1 = expectRegister(instr, 1);
        final var rs2 = expectRegister(instr, 2);
        if (rd < 0 || rs1 < 0 || rs2 < 0) {
            return 0;
        }
        return encodeR(rs1, rs2, rd, func.code());
    }

    private int encodeIArith(final ParsedInstruction instr, final OperationCode opcode) {
        if (!checkOperandCount(instr, 3)) {
            return 0;
        }
        final var rd = expectRegister(instr, 0);
        final var rs1 = expectRegister(instr, 1);
        final var imm = resolveImmediate(instr, 2);
        if (rd < 0 || rs1 < 0) {
            return 0;
        }
        return encodeI(opcode.code(), rs1, rd, imm);
    }

    private int encodeILoad(final ParsedInstruction instr, final OperationCode opcode) {
        if (!checkOperandCount(instr, 2)) {
            return 0;
        }
        final var rd = expectRegister(instr, 0);
        final var mem = resolveMemory(instr, 1);
        if (rd < 0 || mem == null) {
            return 0;
        }
        return encodeI(opcode.code(), mem.baseReg(), rd, mem.offset());
    }

    private int encodeIStore(final ParsedInstruction instr, final OperationCode opcode) {
        if (!checkOperandCount(instr, 2)) {
            return 0;
        }
        final var mem = resolveMemory(instr, 0);
        final var dataReg = expectRegister(instr, 1);
        if (mem == null || dataReg < 0) {
            return 0;
        }
        return encodeI(opcode.code(), mem.baseReg(), dataReg, mem.offset());
    }

    private int encodeIBranch(final ParsedInstruction instr, final OperationCode opcode, final int addr) {
        if (!checkOperandCount(instr, 2)) {
            return 0;
        }
        final var rs1 = expectRegister(instr, 0);
        final var offset = resolveBranchTarget(instr, 1, addr);
        if (rs1 < 0) {
            return 0;
        }
        if (offset < Short.MIN_VALUE || offset > Short.MAX_VALUE) {
            addError("Branch offset out of 16-bit signed range", instr, instr.operands().get(1).pos());
        }
        return encodeI(opcode.code(), rs1, 0, offset);
    }

    private int encodeIJumpReg(final ParsedInstruction instr, final OperationCode opcode) {
        if (!checkOperandCount(instr, 1)) {
            return 0;
        }
        final var rs1 = expectRegister(instr, 0);
        if (rs1 < 0) {
            return 0;
        }
        return encodeI(opcode.code(), rs1, 0, 0);
    }

    private int encodeILhi(final ParsedInstruction instr) {
        if (!checkOperandCount(instr, 2)) {
            return 0;
        }
        final var rd = expectRegister(instr, 0);
        final var value = resolveImmediate(instr, 1);
        if (rd < 0) {
            return 0;
        }
        // A number is the upper half itself, a label stands for its whole address
        final var imm = instr.operands().get(1) instanceof LabelImmediateOperand ? value >>> 16 : value;
        return encodeI(OperationCode.LHI.code(), 0, rd, imm);
    }

    private int encodeTrap(final ParsedInstruction instr) {
        if (!checkOperandCount(instr, 1)) {
            return 0;
        }
        final var imm = resolveImmediate(instr, 0);
        return encodeI(OperationCode.TRAP.code(), 0, 0, imm);
    }

    private int encodeJFormat(final ParsedInstruction instr, final OperationCode opcode, final int addr) {
        if (!checkOperandCount(instr, 1)) {
            return 0;
        }
        final var distance = resolveBranchTarget(instr, 0, addr);
        final var minDist = -(1 << 25);
        final var maxDist = (1 << 25) - 1;
        if (distance < minDist || distance > maxDist) {
            addError("Jump distance out of 26-bit signed range", instr, instr.operands().getFirst().pos());
        }
        return encodeJ(opcode.code(), distance);
    }

    private static int encodeR(final int rs1, final int rs2, final int rd, final int func) {
        return (OperationCode.SPECIAL.code() << 26) | (rs1 << 21) | (rs2 << 16) | (rd << 11) | func;
    }

    private static int encodeI(final int opcode, final int rs1, final int rd, final int imm16) {
        return (opcode << 26) | (rs1 << 21) | (rd << 16) | (imm16 & 0xFFFF);
    }

    private static int encodeJ(final int opcode, final int dist26) {
        return (opcode << 26) | (dist26 & 0x03FF_FFFF);
    }

    private int expectRegister(final ParsedInstruction instr, final int index) {
        final var op = instr.operands().get(index);
        if (op instanceof final RegisterOperand reg) {
            return reg.number();
        }
        addError("Expected register operand", instr, op.pos());
        return -1;
    }

    private int resolveImmediate(final ParsedInstruction instr, final int index) {
        final var op = instr.operands().get(index);
        if (op instanceof final ImmediateOperand imm) {
            checkImmediate(instr, imm.value(), imm.hexadecimal(), imm.pos());
            return imm.value();
        }
        if (op instanceof final LabelImmediateOperand labelImm) {
            final var addr = resolveLabel(instr, labelImm.name(), labelImm.pos());
            if (!UNSIGNED_FIELD_INSTRUCTIONS.contains(instr.opcode())) {
                checkLabelAddress(instr, labelImm.name(), addr, labelImm.pos());
            }
            return addr;
        }
        addError("Expected immediate or label operand", instr, op.pos());
        return 0;
    }

    /// Resolves a memory operand at the given index. Returns `null` on error.
    private MemoryAddress resolveMemory(final ParsedInstruction instr, final int index) {
        final var op = instr.operands().get(index);
        if (op instanceof final MemoryOperand mem) {
            checkImmediate(instr, mem.offset(), mem.hexadecimal(), mem.pos());
            return new MemoryAddress(mem.offset(), mem.baseReg());
        }
        if (op instanceof final LabelMemoryOperand labelMem) {
            final var addr = resolveLabel(instr, labelMem.offsetLabel(), labelMem.pos());
            checkLabelAddress(instr, labelMem.offsetLabel(), addr, labelMem.pos());
            return new MemoryAddress(addr, labelMem.baseReg());
        }
        addError("Expected memory operand", instr, op.pos());
        return null;
    }

    private int resolveBranchTarget(final ParsedInstruction instr, final int index, final int instrAddr) {
        final var op = instr.operands().get(index);
        if (op instanceof final LabelOperand label) {
            final var targetAddr = resolveLabel(instr, label.name(), label.pos());
            return targetAddr - (instrAddr + 4);
        }
        addError("Expected label operand", instr, op.pos());
        return 0;
    }

    private int resolveLabel(final ParsedInstruction instr, final String name, final TextPosition pos) {
        final var addr = this.symbols.get(name);
        if (addr == null) {
            addError("Undefined label '" + name + "'", instr, pos);
            return 0;
        }
        return addr.intValue();
    }

    private boolean checkOperandCount(final ParsedInstruction instr, final int expected) {
        if (instr.operands().size() != expected) {
            addError("Expected " + expected + " operand(s) for '" + instr.opcode()
                    + "', got " + instr.operands().size(), instr);
            return false;
        }
        return true;
    }

    private static void emitWord(final byte[] buf, final int offset, final int value) {
        buf[offset] = (byte) (value >>> 24);
        buf[offset + 1] = (byte) (value >>> 16);
        buf[offset + 2] = (byte) (value >>> 8);
        buf[offset + 3] = (byte) value;
    }

    private static void emitHalf(final byte[] buf, final int offset, final int value) {
        buf[offset] = (byte) (value >>> 8);
        buf[offset + 1] = (byte) value;
    }

    private static String stringValue(final ParsedDataDeclaration decl) {
        return (String) decl.values().getFirst();
    }

    private static int intValue(final ParsedDataDeclaration decl, final int index) {
        return ((Integer) decl.values().get(index)).intValue();
    }

    private void checkRanges(final ParsedDataDeclaration decl, final int bits) {
        for (var i = 0; i < decl.values().size(); i++) {
            checkRange(intValue(decl, i), bits, decl, decl.valuePositions().get(i));
        }
    }

    private void checkRange(final int value, final int bits, final ParsedElement element, final TextPosition pos) {
        if (value < -(1 << (bits - 1)) || value >= 1 << bits) {
            addDiagnostic(Diagnostic.Severity.WARNING,
                    "Value " + value + " does not fit into " + bits + " bits and is truncated",
                    element.sourceId(), pos);
        }
    }

    /// A hexadecimal number is taken as a bit pattern, which may use the sign bit.
    private void checkImmediate(final ParsedInstruction instr, final int value, final boolean hexadecimal,
            final TextPosition pos) {
        checkRange(value, 16, instr, pos);
        if (!hexadecimal && value > Short.MAX_VALUE && value < 1 << 16
                && !UNSIGNED_FIELD_INSTRUCTIONS.contains(instr.opcode())) {
            addDiagnostic(Diagnostic.Severity.WARNING, "Value " + value
                    + " does not fit into a signed 16-bit field and becomes " + (short) value, instr.sourceId(), pos);
        }
    }

    /// The processor extends the sign of the 16-bit field, so a higher address would
    /// become another one.
    private void checkLabelAddress(final ParsedInstruction instr, final String name, final int addr,
            final TextPosition pos) {
        if (addr > Short.MAX_VALUE) {
            addDiagnostic(Diagnostic.Severity.WARNING, "Address " + addr + " of label '" + name
                    + "' does not fit into a signed 16-bit field and is truncated", instr.sourceId(), pos);
        }
    }

    private void addError(final String msg, final ParsedElement element) {
        addError(msg, element, element.pos());
    }

    private void addError(final String msg, final ParsedElement element, final TextPosition pos) {
        addDiagnostic(Diagnostic.Severity.ERROR, msg, element.sourceId(), pos);
    }

    private void addDiagnostic(final Diagnostic.Severity severity, final String msg, final UUID sourceId,
            final TextPosition pos) {
        this.diagnostics.add(new Diagnostic(Diagnostic.Stage.COMPILING, severity, sourceId, pos, msg));
    }

    private boolean hasErrors() {
        return this.diagnostics.stream().anyMatch(d -> d.severity() == Diagnostic.Severity.ERROR);
    }
}
