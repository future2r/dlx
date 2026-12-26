package name.ulbricht.dlx.asm.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.dlx.asm.Diagnostic;
import name.ulbricht.dlx.asm.linker.BufferProvider;
import name.ulbricht.dlx.asm.linker.LinkedProgram;
import name.ulbricht.dlx.asm.linker.Linker;
import name.ulbricht.dlx.util.TextPosition;

@SuppressWarnings("boxing")
@DisplayName("Parser")
final class ParserTest {

    /// Fixed sourceId reused as both the lexer's program id and the
    /// expected sourceId on every constructed [ParsedDataDeclaration] /
    /// [ParsedInstruction] so equality checks against literal expected
    /// values match.
    private static final UUID SOURCE_ID = UUID.fromString("00000000-0000-0000-0000-0000000000aa");

    /// Stands for the positions of labels, operands and values, which have tests of their own.
    private static final TextPosition ANYWHERE = new TextPosition(0, 0);

    @Nested
    @DisplayName("Segments")
    final class Segments {

        @Test
        @DisplayName("Empty source produces empty program")
        void emptySource() {
            final var program = parse("");
            assertTrue(program.data().isEmpty());
            assertTrue(program.code().isEmpty());
        }

        @Test
        @DisplayName(".data segment switch")
        void segmentSwitchData() {
            final var program = parse(".data");
            assertTrue(program.data().isEmpty());
            assertTrue(program.code().isEmpty());
        }

        @Test
        @DisplayName(".text segment switch")
        void segmentSwitchText() {
            final var program = parse(".text");
            assertTrue(program.data().isEmpty());
            assertTrue(program.code().isEmpty());
        }

        @Test
        @DisplayName("Multiple sections are merged")
        void mergeMultipleSections() {
            final var program = parse("""
                    .data
                    .word 1
                    .text
                    trap 0
                    .data
                    .word 2""");
            assertIterableEquals(
                    List.of(
                            declaration(pos(0, 0), null, "word", List.of(1)),
                            declaration(pos(0, 0), null, "word", List.of(2))),
                    // note: positions differ — normalise to a fixed pos for comparison
                    program.data().stream()
                            .map(d -> declaration(pos(0, 0), null, d.directive(), d.values()))
                            .toList());
            assertEquals(1, program.code().size());
            assertEquals("trap", program.code().getFirst().opcode());
        }
    }

    @Nested
    @DisplayName("Data directives")
    final class DataDirectives {

        @Test
        @DisplayName(".word with single value")
        void wordSingle() {
            final var program = parse("""
                    .data
                    .word 42""");
            assertIterableEquals(
                    List.of(declaration(pos(1, 0), null, "word", List.of(42))),
                    withoutPositions(program.data()));
            assertTrue(program.code().isEmpty());
        }

        @Test
        @DisplayName(".word with multiple values")
        void wordMultiple() {
            final var program = parse("""
                    .data
                    .word 1, 2, 3""");
            assertIterableEquals(
                    List.of(declaration(pos(1, 0), null, "word", List.of(1, 2, 3))),
                    withoutPositions(program.data()));
        }

        @Test
        @DisplayName(".word with hex value")
        void wordHex() {
            final var program = parse("""
                    .data
                    .word 0xBABE123""");
            assertIterableEquals(
                    List.of(declaration(pos(1, 0), null, "word", List.of(0xBABE123))),
                    withoutPositions(program.data()));
        }

        @Test
        @DisplayName(".half with negative value")
        void halfNegative() {
            final var program = parse("""
                    .data
                    .half -1000""");
            assertIterableEquals(
                    List.of(declaration(pos(1, 0), null, "half", List.of(-1000))),
                    withoutPositions(program.data()));
        }

        @Test
        @DisplayName(".byte directive")
        void byteValue() {
            final var program = parse("""
                    .data
                    .byte 42""");
            assertIterableEquals(
                    List.of(declaration(pos(1, 0), null, "byte", List.of(42))),
                    withoutPositions(program.data()));
        }

        @Test
        @DisplayName(".ascii directive")
        void asciiDirective() {
            final var program = parse("""
                    .data
                    .ascii "Hello, World!" \s""");
            assertIterableEquals(
                    List.of(declaration(pos(1, 0), null, "ascii", List.of("Hello, World!"))),
                    withoutPositions(program.data()));
        }

        @Test
        @DisplayName(".asciiz directive")
        void asciizDirective() {
            final var program = parse("""
                    .data
                    .asciiz "hi" \s""");
            assertIterableEquals(
                    List.of(declaration(pos(1, 0), null, "asciiz", List.of("hi"))),
                    withoutPositions(program.data()));
        }

        @Test
        @DisplayName(".space directive")
        void spaceDirective() {
            final var program = parse("""
                    .data
                    .space 100""");
            assertIterableEquals(
                    List.of(declaration(pos(1, 0), null, "space", List.of(100))),
                    withoutPositions(program.data()));
        }

        @Test
        @DisplayName(".align directive")
        void alignDirective() {
            final var program = parse("""
                    .data
                    .align 4""");
            assertIterableEquals(
                    List.of(declaration(pos(1, 0), null, "align", List.of(4))),
                    withoutPositions(program.data()));
        }

        @Test
        @DisplayName("Label on data declaration")
        void labelOnData() {
            final var program = parse("""
                    .data
                    op: .word 0""");
            assertIterableEquals(
                    List.of(declaration(pos(1, 4), "op", "word", List.of(0))),
                    withoutPositions(program.data()));
        }
    }

    @Nested
    @DisplayName("Labels")
    final class Labels {

        @Test
        @DisplayName("Label-only line floats to next")
        void labelFloatsToNextLine() {
            final var program = parse("""
                    .text
                    main:
                    trap 0""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(2, 0), label("main"), "trap",
                            List.of(new ImmediateOperand(ANYWHERE, 0, false)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("Label on instruction line overrides pending label")
        void labelOnSameLineWins() {
            final var program = new Parser().parse(lex("""
                    .text
                    foo:
                    bar: trap 0"""));
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(2, 5), label("bar"), "trap",
                            List.of(new ImmediateOperand(ANYWHERE, 0, false)))),
                    withoutOperandPositions(program.code()));
        }
    }

    @Nested
    @DisplayName("Instructions")
    final class Instructions {

        @Test
        @DisplayName("trap instruction — single immediate operand")
        void trapInstruction() {
            final var program = parse("""
                    .text
                    trap 0""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "trap",
                            List.of(new ImmediateOperand(ANYWHERE, 0, false)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("add — R-format Rd, Rs1, Rs2")
        void addInstruction() {
            final var program = parse("""
                    .text
                    add r3, r1, r2""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "add",
                            List.of(new RegisterOperand(ANYWHERE, 3), new RegisterOperand(ANYWHERE, 1),
                                    new RegisterOperand(ANYWHERE, 2)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("sub — R-format Rd, Rs1, Rs2")
        void subInstruction() {
            final var program = parse("""
                    .text
                    sub r3, r1, r2""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "sub",
                            List.of(new RegisterOperand(ANYWHERE, 3), new RegisterOperand(ANYWHERE, 1),
                                    new RegisterOperand(ANYWHERE, 2)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("addi — I-format Rd, Rs1, Imm")
        void addiInstruction() {
            final var program = parse("""
                    .text
                    addi r2, r1, 10""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "addi",
                            List.of(new RegisterOperand(ANYWHERE, 2), new RegisterOperand(ANYWHERE, 1),
                                    new ImmediateOperand(ANYWHERE, 10, false)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("addi with label immediate — address load")
        void addiLabelImmediate() {
            final var program = parse("""
                    .text
                    addi r1, r0, str""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "addi",
                            List.of(new RegisterOperand(ANYWHERE, 1), new RegisterOperand(ANYWHERE, 0),
                                    new LabelImmediateOperand(ANYWHERE, "str")))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("addi with negative immediate")
        void addiNegativeImmediate() {
            final var program = parse("""
                    .text
                    addi r2, r1, -5""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "addi",
                            List.of(new RegisterOperand(ANYWHERE, 2), new RegisterOperand(ANYWHERE, 1),
                                    new ImmediateOperand(ANYWHERE, -5, false)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("lw with integer offset")
        void lwWithIntOffset() {
            final var program = parse("""
                    .text
                    lw r2, 100(r0)""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "lw",
                            List.of(new RegisterOperand(ANYWHERE, 2), new MemoryOperand(ANYWHERE, 100, false, 0)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("lw with label offset")
        void lwWithLabelOffset() {
            final var program = parse("""
                    .text
                    lw r1, op(r0)""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "lw",
                            List.of(new RegisterOperand(ANYWHERE, 1),
                                    new LabelMemoryOperand(ANYWHERE, "op", 0)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("lw with non-zero base register")
        void lwWithNonZeroBase() {
            final var program = parse("""
                    .text
                    lw r1, 8(r3)""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "lw",
                            List.of(new RegisterOperand(ANYWHERE, 1), new MemoryOperand(ANYWHERE, 8, false, 3)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("sw with integer offset")
        void swWithIntOffset() {
            final var program = parse("""
                    .text
                    sw 8(r0), r2""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "sw",
                            List.of(new MemoryOperand(ANYWHERE, 8, false, 0), new RegisterOperand(ANYWHERE, 2)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("sw with label offset")
        void swWithLabelOffset() {
            final var program = parse("""
                    .text
                    sw op(r0), r2""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "sw",
                            List.of(new LabelMemoryOperand(ANYWHERE, "op", 0),
                                    new RegisterOperand(ANYWHERE, 2)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("lhi — Rd, Imm")
        void lhiInstruction() {
            final var program = parse("""
                    .text
                    lhi r1, 0x1234""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "lhi",
                            List.of(new RegisterOperand(ANYWHERE, 1), new ImmediateOperand(ANYWHERE, 0x1234, true)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("lhi with label immediate — upper address half")
        void lhiLabelImmediate() {
            final var program = parse("""
                    .text
                    lhi r1, str""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "lhi",
                            List.of(new RegisterOperand(ANYWHERE, 1),
                                    new LabelImmediateOperand(ANYWHERE, "str")))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("ori with label immediate — lower address half")
        void oriLabelImmediate() {
            final var program = parse("""
                    .text
                    ori r1, r1, str""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "ori",
                            List.of(new RegisterOperand(ANYWHERE, 1), new RegisterOperand(ANYWHERE, 1),
                                    new LabelImmediateOperand(ANYWHERE, "str")))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("beqz — Rs, Label")
        void beqzInstruction() {
            final var program = parse("""
                    .text
                    beqz r1, loop""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "beqz",
                            List.of(new RegisterOperand(ANYWHERE, 1), new LabelOperand(ANYWHERE, "loop")))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("bnez — Rs, Label")
        void bnezInstruction() {
            final var program = parse("""
                    .text
                    bnez r2, end""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "bnez",
                            List.of(new RegisterOperand(ANYWHERE, 2), new LabelOperand(ANYWHERE, "end")))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("j — Label")
        void jInstruction() {
            final var program = parse("""
                    .text
                    j loop""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "j",
                            List.of(new LabelOperand(ANYWHERE, "loop")))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("jal — Label")
        void jalInstruction() {
            final var program = parse("""
                    .text
                    jal func""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "jal",
                            List.of(new LabelOperand(ANYWHERE, "func")))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("jr — Rs")
        void jrInstruction() {
            final var program = parse("""
                    .text
                    jr r31""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "jr",
                            List.of(new RegisterOperand(ANYWHERE, 31)))),
                    withoutOperandPositions(program.code()));
        }

        @Test
        @DisplayName("jalr — Rs")
        void jalrInstruction() {
            final var program = parse("""
                    .text
                    jalr r1""");
            assertIterableEquals(
                    List.of(new ParsedInstruction(SOURCE_ID, pos(1, 0), null, "jalr",
                            List.of(new RegisterOperand(ANYWHERE, 1)))),
                    withoutOperandPositions(program.code()));
        }
    }

    @Nested
    @DisplayName("Complete programs")
    final class Programs {

        @Test
        @DisplayName("Simple program")
        void simpleProgram() {
            final var program = parse("""
                    ; My program
                    .data
                    op: .word 42
                    .text
                    main:
                        lw r1, op(r0)
                        addi r2, r1, 10
                        sw op(r0), r2
                        trap 0""");

            assertIterableEquals(
                    List.of(declaration(pos(2, 4), "op", "word", List.of(42))),
                    withoutPositions(program.data()));

            assertIterableEquals(
                    List.of(
                            new ParsedInstruction(SOURCE_ID, pos(5, 4), label("main"), "lw",
                                    List.of(new RegisterOperand(ANYWHERE, 1),
                                            new LabelMemoryOperand(ANYWHERE, "op",
                                                    0))),
                            new ParsedInstruction(SOURCE_ID, pos(6, 4), null, "addi",
                                    List.of(new RegisterOperand(ANYWHERE, 2),
                                            new RegisterOperand(ANYWHERE, 1),
                                            new ImmediateOperand(ANYWHERE, 10, false))),
                            new ParsedInstruction(SOURCE_ID, pos(7, 4), null, "sw",
                                    List.of(new LabelMemoryOperand(ANYWHERE, "op", 0),
                                            new RegisterOperand(ANYWHERE, 2))),
                            new ParsedInstruction(SOURCE_ID, pos(8, 4), null, "trap",
                                    List.of(new ImmediateOperand(ANYWHERE, 0, false)))),
                    withoutOperandPositions(program.code()));
        }
    }

    @Nested
    @DisplayName("Error handling")
    final class ErrorHandling {

        @Test
        @DisplayName("A label in front of .include is reported")
        void errorLabelBeforeInclude() {
            final var program = new Parser().parse(lex("part: .include \"part.s\""));

            assertEquals(List.of(".include must be at the start of a line, without a label"),
                    program.diagnostics().stream().map(Diagnostic::message).toList());
        }

        @Test
        @DisplayName("Unsupported directive produces error")
        void errorUnsupportedDirective() {
            final var program = new Parser().parse(lex(".float 1.0"));

            assertTrue(program.data().isEmpty());
            assertTrue(program.code().isEmpty());
            // parser error: ".float" not supported
            assertEquals(1, program.diagnostics().size());
        }

        @Test
        @DisplayName("Error recovery continues on next line")
        void errorRecoveryAfterBadLine() {
            final var program = new Parser().parse(lex("""
                    .text
                    42
                    trap 0"""));

            assertEquals(1, program.diagnostics().size());
            assertEquals(1, program.code().size());
            assertEquals("trap", program.code().getFirst().opcode());
        }

        @Test
        @DisplayName("Missing operand produces error")
        void errorMissingOperand() {
            final var program = new Parser().parse(lex("""
                    .text
                    add r1, r2"""));
            assertEquals(1, program.diagnostics().size());
        }
    }

    @Nested
    @DisplayName("Labels without an element")
    final class UnattachedLabels {

        @ParameterizedTest
        @ValueSource(strings = {
            ".text\nlost:\nbar: trap 0",
            ".text\nlost:\n.data\n.word 1",
            ".data\nlost:\n.text\ntrap 0",
            ".text\ntrap 0\nlost:",
            ".text\ntrap 0\nlost:\n\n; comment\n"
        })
        @DisplayName("A label that names no element produces a warning")
        void warning(final String source) {
            final var program = new Parser().parse(lex(source));

            assertEquals(1, program.diagnostics().size());
            final var diagnostic = program.diagnostics().getFirst();
            assertEquals(Diagnostic.Severity.WARNING, diagnostic.severity());
            assertEquals("Label 'lost' is ignored: no instruction or data declaration follows",
                    diagnostic.message());
            assertEquals(source.lines().toList().indexOf("lost:"), diagnostic.pos().line());
        }

        @Test
        @DisplayName("Empty lines and comments may follow a label")
        void emptyLines() {
            final var program = parse(".text\nfoo:\n\n; comment\ntrap 0");
            assertEquals("foo", program.code().getFirst().label().name());
        }
    }

    @Nested
    @DisplayName("Positions")
    final class Positions {

        @ParameterizedTest
        @CsvSource({
            "'add r1, r22, r3', 'r1,r22,r3'", "'addi r1, r0, -5', 'r1,r0,-5'", "'addi r1, r0, str', 'r1,r0,str'",
            "'lw r2, 100(r0)', 'r2,100'", "'sw op(r0), r2', 'op,r2'", "'beqz r1, Loop', 'r1,Loop'" })
        @DisplayName("Every operand knows its text, a memory operand its offset")
        void operands(final String line, final String texts) {
            final var instruction = parse(".text\n" + line).code().getFirst();

            assertEquals(List.of(texts.split(",")), instruction.operands().stream()
                    .map(operand -> textAt(line, operand.pos())).toList());
            assertTrue(instruction.operands().stream().allMatch(operand -> operand.pos().line() == 1));
        }

        @ParameterizedTest
        @CsvSource({ "'.word 1, 0x20, 1', '1;0x20;1'", "'.asciiz \"a, b\"', '\"a, b\"'", "'.space 100', '100'" })
        @DisplayName("Every value of a declaration knows its text")
        void values(final String line, final String texts) {
            final var declaration = parse(".data\n" + line).data().getFirst();

            assertEquals(List.of(texts.split(";")), declaration.valuePositions().stream()
                    .map(position -> textAt(line, position)).toList());
        }

        @Test
        @DisplayName("A label knows its own line")
        void label() {
            assertEquals(new LabelDefinition(SOURCE_ID, "main", new TextPosition(1, 0, 5)),
                    parse(".text\nMain:\n\ntrap 0").code().getFirst().label());
        }

        private static String textAt(final String line, final TextPosition position) {
            return line.substring(position.column(), position.column() + position.length());
        }
    }

    private static LabelDefinition label(final String name) {
        return new LabelDefinition(SOURCE_ID, name, ANYWHERE);
    }

    /// {@return a declaration whose label and values have no real positions}
    private static ParsedDataDeclaration declaration(final TextPosition pos, final String label,
            final String directive, final List<Object> values) {
        return new ParsedDataDeclaration(SOURCE_ID, pos, label == null ? null : label(label), directive, values,
                Collections.nCopies(values.size(), ANYWHERE));
    }

    private static List<ParsedDataDeclaration> withoutPositions(final List<ParsedDataDeclaration> data) {
        return data.stream()
                .map(d -> declaration(d.pos(), d.label() == null ? null : d.label().name(), d.directive(), d.values()))
                .toList();
    }

    private static List<ParsedInstruction> withoutOperandPositions(final List<ParsedInstruction> code) {
        return code.stream()
                .map(i -> new ParsedInstruction(i.sourceId(), i.pos(),
                        i.label() == null ? null : label(i.label().name()), i.opcode(),
                        i.operands().stream().map(ParserTest::withoutPosition).toList()))
                .toList();
    }

    private static Operand withoutPosition(final Operand operand) {
        return switch (operand) {
            case final RegisterOperand o -> new RegisterOperand(ANYWHERE, o.number());
            case final ImmediateOperand o -> new ImmediateOperand(ANYWHERE, o.value(), o.hexadecimal());
            case final LabelImmediateOperand o -> new LabelImmediateOperand(ANYWHERE, o.name());
            case final LabelOperand o -> new LabelOperand(ANYWHERE, o.name());
            case final MemoryOperand o -> new MemoryOperand(ANYWHERE, o.offset(), o.hexadecimal(), o.baseReg());
            case final LabelMemoryOperand o -> new LabelMemoryOperand(ANYWHERE, o.offsetLabel(), o.baseReg());
        };
    }

    private static TextPosition pos(final int line, final int col) {
        return new TextPosition(line, col);
    }

    private static ParsedProgram parse(final String source) {
        final var program = new Parser().parse(lex(source));
        assertTrue(program.diagnostics().isEmpty(),
                "Expected no diagnostics but got: " + program.diagnostics());
        return program;
    }

    private static LinkedProgram lex(final String source) {
        return new Linker().link(SOURCE_ID, null, source, BufferProvider.NONE);
    }
}
