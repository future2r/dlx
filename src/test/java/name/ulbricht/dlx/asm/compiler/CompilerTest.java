package name.ulbricht.dlx.asm.compiler;

import static name.ulbricht.dlx.asm.TestPrograms.compile;
import static name.ulbricht.dlx.asm.TestPrograms.compileWithErrors;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.dlx.asm.Diagnostic;
import name.ulbricht.dlx.asm.linker.BufferProvider;
import name.ulbricht.dlx.asm.linker.Linker;
import name.ulbricht.dlx.asm.parser.Parser;
import name.ulbricht.dlx.simulator.CPU;
import name.ulbricht.dlx.util.TextPosition;

@DisplayName("Compiler")
final class CompilerTest {

    @Nested
    @DisplayName("Data section")
    final class DataSection {

        @Test
        @DisplayName(".word emits 4 bytes big-endian")
        void wordEncoding() {
            final var compiled = compile("""
                    .data
                    .word 10""");
            assertArrayEquals(new byte[] { 0, 0, 0, 10 }, compiled.program());
        }

        @Test
        @DisplayName(".word with multiple values")
        void wordMultiple() {
            final var compiled = compile("""
                    .data
                    .word 10, 32""");
            assertArrayEquals(new byte[] { 0, 0, 0, 10, 0, 0, 0, 32 }, compiled.program());
        }

        @Test
        @DisplayName(".half emits 2 bytes big-endian")
        void halfEncoding() {
            final var compiled = compile("""
                    .data
                    .half 0x1234""");
            assertArrayEquals(new byte[] { 0x12, 0x34 }, compiled.program());
        }

        @Test
        @DisplayName(".byte emits 1 byte")
        void byteEncoding() {
            final var compiled = compile("""
                    .data
                    .byte 42""");
            assertArrayEquals(new byte[] { 42 }, compiled.program());
        }

        @Test
        @DisplayName(".ascii emits string bytes without terminator")
        void asciiEncoding() {
            final var compiled = compile(".data\n.ascii \"Hi\"");
            assertArrayEquals(new byte[] { 'H', 'i' }, compiled.program());
        }

        @Test
        @DisplayName(".asciiz emits string bytes with null terminator")
        void asciizEncoding() {
            final var compiled = compile(".data\n.asciiz \"Hi\"");
            assertArrayEquals(new byte[] { 'H', 'i', 0 }, compiled.program());
        }

        @Test
        @DisplayName(".space emits zero bytes")
        void spaceEncoding() {
            final var compiled = compile("""
                    .data
                    .space 4""");
            assertArrayEquals(new byte[] { 0, 0, 0, 0 }, compiled.program());
        }

        @Test
        @DisplayName(".align pads to boundary")
        void alignEncoding() {
            final var compiled = compile("""
                    .data
                    .byte 1
                    .align 2
                    .word 42""");
            // 1 byte + 3 padding + 4 word = 8 bytes
            assertEquals(8, compiled.program().length);
            assertEquals(1, compiled.program()[0]);
            // bytes 1-3 are padding (zero)
            assertEquals(0, compiled.program()[1]);
            assertEquals(0, compiled.program()[2]);
            assertEquals(0, compiled.program()[3]);
            // word 42 at offset 4
            assertEquals(0, compiled.program()[4]);
            assertEquals(0, compiled.program()[5]);
            assertEquals(0, compiled.program()[6]);
            assertEquals(42, compiled.program()[7]);
        }

        @Test
        @DisplayName(".align 0 is a no-op")
        void alignZero() {
            final var compiled = compile("""
                    .data
                    .byte 1
                    .align 0
                    .byte 2""");
            assertEquals(2, compiled.program().length);
            assertEquals(1, compiled.program()[0]);
            assertEquals(2, compiled.program()[1]);
        }

        @Test
        @DisplayName(".align 1 pads to halfword boundary")
        void alignOne() {
            final var compiled = compile("""
                    .data
                    .byte 1
                    .align 1
                    .byte 2""");
            // 1 byte + 1 padding + 1 byte = 3 bytes
            assertEquals(3, compiled.program().length);
            assertEquals(1, compiled.program()[0]);
            assertEquals(0, compiled.program()[1]); // padding
            assertEquals(2, compiled.program()[2]);
        }

        @Test
        @DisplayName(".align 3 pads to doubleword boundary")
        void alignThree() {
            final var compiled = compile("""
                    .data
                    .byte 1
                    .align 3
                    .byte 2""");
            // 1 byte + 7 padding + 1 byte = 9 bytes
            assertEquals(9, compiled.program().length);
            assertEquals(1, compiled.program()[0]);
            assertEquals(2, compiled.program()[8]);
        }

        @Test
        @DisplayName("Data labels resolve to correct addresses")
        void dataLabels() {
            // 3 instructions × 4 bytes = 12 bytes of code at 0x00–0x0B
            // a: .word 10 at addr 12 (0x0C)
            // b: .word 20 at addr 16 (0x10)
            // lw r1, a(r0) should encode offset=12
            // lw r2, b(r0) should encode offset=16
            final var compiled = compile("""
                    .data
                    a: .word 10
                    b: .word 20
                    .text
                    lw r1, a(r0)
                    lw r2, b(r0)
                    trap 0""");
            // Check instruction at offset 0: lw r1, 12(r0)
            // opcode LW=0x23, rs1=0, rd=1, imm=12
            final var word0 = readWord(compiled.program(), 0);
            assertEquals(0x8C01000C, word0); // (0x23<<26)|(0<<21)|(1<<16)|12
            // Check instruction at offset 4: lw r2, 16(r0)
            final var word1 = readWord(compiled.program(), 4);
            assertEquals(0x8C020010, word1); // (0x23<<26)|(0<<21)|(2<<16)|16
        }
    }

    @Nested
    @DisplayName("Instruction encoding")
    final class InstructionEncoding {

        @Test
        @DisplayName("R-format: add r3, r1, r2")
        void rFormatAdd() {
            final var compiled = compile("""
                    .text
                    add r3, r1, r2""");
            // SPECIAL(0)<<26 | rs1=1<<21 | rs2=2<<16 | rd=3<<11 | ADD=0x20
            final var word = readWord(compiled.program(), 0);
            assertEquals(0x00221820, word);
        }

        @Test
        @DisplayName("R-format: sll r5, r3, r2")
        void rFormatSll() {
            final var compiled = compile("""
                    .text
                    sll r5, r3, r2""");
            // SPECIAL<<26 | rs1=3<<21 | rs2=2<<16 | rd=5<<11 | SLL=0x04
            final var word = readWord(compiled.program(), 0);
            assertEquals(0x00622804, word);
        }

        @Test
        @DisplayName("I-format: addi r1, r0, 10")
        void iFormatAddi() {
            final var compiled = compile("""
                    .text
                    addi r1, r0, 10""");
            // ADDI=0x08<<26 | rs1=0<<21 | rd=1<<16 | imm=10
            final var word = readWord(compiled.program(), 0);
            assertEquals(0x2001000A, word);
        }

        @Test
        @DisplayName("I-format: addi with negative immediate")
        void iFormatAddiNegative() {
            final var compiled = compile("""
                    .text
                    addi r1, r0, -1""");
            // ADDI=0x08<<26 | rs1=0<<21 | rd=1<<16 | imm=0xFFFF
            final var word = readWord(compiled.program(), 0);
            assertEquals(0x2001FFFF, word);
        }

        @Test
        @DisplayName("I-format load: lw r1, 8(r3)")
        void iFormatLoad() {
            final var compiled = compile("""
                    .text
                    lw r1, 8(r3)""");
            // LW=0x23<<26 | rs1=3<<21 | rd=1<<16 | imm=8
            final var word = readWord(compiled.program(), 0);
            assertEquals(0x8C610008, word);
        }

        @Test
        @DisplayName("I-format store: sw 8(r0), r2")
        void iFormatStore() {
            final var compiled = compile("""
                    .text
                    sw 8(r0), r2""");
            // SW=0x2B<<26 | rs1=0<<21 | rd=2<<16 | imm=8
            final var word = readWord(compiled.program(), 0);
            assertEquals(0xAC020008, word);
        }

        @Test
        @DisplayName("I-format branch: beqz with forward label")
        void iFormatBranch() {
            final var compiled = compile("""
                    .text
                    beqz r1, end
                    addi r2, r0, 1
                    end: trap 0""");
            // beqz at addr 0, end at addr 8: offset = 8 - (0+4) = 4
            // BEQZ=0x04<<26 | rs1=1<<21 | rd=0<<16 | imm=4
            final var word = readWord(compiled.program(), 0);
            assertEquals(0x10200004, word);
        }

        @Test
        @DisplayName("I-format branch: bnez with backward label")
        void iFormatBranchBackward() {
            final var compiled = compile("""
                    .text
                    loop: addi r1, r1, -1
                    bnez r1, loop""");
            // bnez at addr 4, loop at addr 0: offset = 0 - (4+4) = -8 = 0xFFF8
            final var word = readWord(compiled.program(), 4);
            assertEquals(0x1420FFF8, word);
        }

        @Test
        @DisplayName("I-format: jr r31")
        void iFormatJr() {
            final var compiled = compile("""
                    .text
                    jr r31""");
            // JR=0x10<<26 | rs1=31<<21 | 0
            final var word = readWord(compiled.program(), 0);
            assertEquals(0x43E00000, word);
        }

        @Test
        @DisplayName("I-format: lhi r1, 0x1234")
        void iFormatLhi() {
            final var compiled = compile("""
                    .text
                    lhi r1, 0x1234""");
            // LHI=0x0F<<26 | rs1=0<<21 | rd=1<<16 | imm=0x1234
            final var word = readWord(compiled.program(), 0);
            assertEquals(0x3C011234, word);
        }

        @Test
        @DisplayName("trap 0 encodes to 0xFC000000")
        void trapEncoding() {
            final var compiled = compile("""
                    .text
                    trap 0""");
            final var word = readWord(compiled.program(), 0);
            assertEquals(0xFC000000, word);
        }

        @Test
        @DisplayName("J-format: j with forward label")
        void jFormatJump() {
            final var compiled = compile("""
                    .text
                    j end
                    addi r1, r0, 1
                    end: trap 0""");
            // j at addr 0, end at addr 8: distance = 8 - (0+4) = 4
            // J=0x02<<26 | dist=4
            final var word = readWord(compiled.program(), 0);
            assertEquals(0x08000004, word);
        }

        @Test
        @DisplayName("J-format: jal with label")
        void jFormatJal() {
            final var compiled = compile("""
                    .text
                    jal func
                    trap 0
                    func: jr r31""");
            // jal at addr 0, func at addr 8: distance = 8 - (0+4) = 4
            // JAL=0x03<<26 | dist=4
            final var word = readWord(compiled.program(), 0);
            assertEquals(0x0C000004, word);
        }
    }

    @Nested
    @DisplayName("Error handling")
    final class ErrorHandling {

        @Test
        @DisplayName("Duplicate label produces error")
        void duplicateLabel() {
            final var compiled = compileWithErrors("""
                    .data
                    x: .word 1
                    x: .word 2""");
            assertTrue(compiled.hasErrors());
            assertEquals(0, compiled.program().length);
            assertTrue(compiled.diagnostics().stream()
                    .anyMatch(d -> d.message().contains("Duplicate label")));
        }

        @Test
        @DisplayName("Undefined label produces error")
        void undefinedLabel() {
            final var compiled = compileWithErrors("""
                    .text
                    j nowhere""");
            assertTrue(compiled.hasErrors());
            assertEquals(0, compiled.program().length);
            assertTrue(compiled.diagnostics().stream()
                    .anyMatch(d -> d.message().contains("Undefined label")));
        }

        @Test
        @DisplayName("Negative alignment exponent produces error")
        void alignNegative() {
            final var compiled = compileWithErrors("""
                    .data
                    .align -1""");
            assertTrue(compiled.hasErrors());
            assertEquals(0, compiled.program().length);
            assertTrue(compiled.diagnostics().stream()
                    .anyMatch(d -> d.message()
                            .contains("Alignment exponent must be between 0 and 8")));
        }

        @Test
        @DisplayName("Alignment exponent too large produces error")
        void alignTooLarge() {
            final var compiled = compileWithErrors("""
                    .data
                    .align 9""");
            assertTrue(compiled.hasErrors());
            assertEquals(1, compiled.diagnostics().size(), "The error must be reported once");
            assertEquals(0, compiled.program().length);
            assertTrue(compiled.diagnostics().stream()
                    .anyMatch(d -> d.message()
                            .contains("Alignment exponent must be between 0 and 8")));
        }
    }

    @Nested
    @DisplayName("Positions of problems")
    final class Positions {

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {
            ".text;j nowhere | nowhere", ".text;beqz r1, nowhere | nowhere", ".text;addi r1, r0, nowhere | nowhere",
            ".text;lw r1, nowhere(r0) | nowhere", ".text;addi r1, r0, 70000 | 70000", ".text;sw 40000(r0), r1 | 40000",
            ".data;.byte 1, 300, 2 | 300", ".data;.half 70000 | 70000", ".data;.space -1 | -1", ".data;.align 9 | 9",
            ".data;x: .word 1;x: .word 2 | x:", ".data;.space 40000;x: .word 1;.text;addi r1, r0, x | x" })
        @DisplayName("A problem is reported at the operand, value or label that causes it")
        void positions(final String source, final String text) {
            final var lines = source.split(";");
            final var diagnostics = compileWithErrors(String.join("\n", lines)).diagnostics();

            assertEquals(1, diagnostics.size());
            final var pos = diagnostics.getFirst().pos();
            assertEquals(lines.length - 1, pos.line());
            assertEquals(text, lines[pos.line()].substring(pos.column(), pos.column() + pos.length()));
        }

        @Test
        @DisplayName("A duplicate label is reported in its own file, even if its declaration is in another one")
        void labelOfIncludedFile(@TempDir final Path dir) throws IOException {
            Files.writeString(dir.resolve("part.s"), ".data\nx: .word 1\nx:\n");
            final var masterId = UUID.randomUUID();
            final var linked = new Linker().link(masterId, dir.resolve("main.s"), ".include \"part.s\"\n.word 2\n",
                    BufferProvider.NONE);

            final var problem = new Compiler().compile(new Parser().parse(linked)).diagnostics().getFirst();

            assertEquals("Duplicate label 'x'", problem.message());
            assertNotEquals(masterId, problem.sourceId());
            assertEquals(new TextPosition(2, 0, 2), problem.pos());
        }
    }

    @Nested
    @DisplayName("Value ranges")
    final class ValueRanges {

        @ParameterizedTest
        @ValueSource(strings = { "-1", "-2147483648", "2147483647", "33554429" })
        @DisplayName("Negative or too large .space produces an error")
        void invalidSpace(final String size) {
            final var compiled = compileWithErrors(".data\n.word 1\n.space " + size);
            assertTrue(compiled.hasErrors());
            assertEquals(1, compiled.diagnostics().size());
            assertEquals("Invalid size of .space: " + size, compiled.diagnostics().getFirst().message());
        }

        @ParameterizedTest
        @ValueSource(strings = {
            ".data\n.byte 256", ".data\n.byte 1, -129", ".data\n.half 65536", ".data\n.half -32769",
            ".text\naddi r1, r0, 65536", ".text\naddi r1, r0, -32769", ".text\nlhi r1, 65536",
            ".text\nlw r1, 65536(r0)", ".text\nsw -32769(r0), r1", ".text\ntrap 65536"
        })
        @DisplayName("A value that does not fit into its field is truncated with a warning")
        void truncated(final String source) {
            final var compiled = compile(source);
            assertEquals(1, compiled.diagnostics().size());
            final var diagnostic = compiled.diagnostics().getFirst();
            assertEquals(Diagnostic.Severity.WARNING, diagnostic.severity());
            assertTrue(diagnostic.message().contains("does not fit into"), diagnostic::message);
        }

        @ParameterizedTest
        @ValueSource(strings = {
            ".data\n.byte 255, -128", ".data\n.half 65535, -32768", ".data\n.word 0xFFFFFFFF, -2147483648",
            ".text\naddi r1, r0, 0xFFFF", ".text\naddi r1, r0, -32768", ".text\nlw r1, -32768(r0)"
        })
        @DisplayName("The smallest signed and the largest unsigned value fit")
        void limits(final String source) {
            assertEquals(List.of(), compile(source).diagnostics());
        }

        @ParameterizedTest
        @CsvSource({ "8191, true", "8192, false" })
        @DisplayName("A branch reaches at most 32767 bytes")
        void branchRange(final int instructionsBetween, final boolean valid) {
            final var source = ".text\nbeqz r1, end\n" + "trap 1\n".repeat(instructionsBetween) + "end: trap 0";
            final var compiled = compileWithErrors(source);
            assertEquals(Boolean.valueOf(valid), Boolean.valueOf(!compiled.hasErrors()));
            if (!valid) {
                assertEquals("Branch offset out of 16-bit signed range", compiled.diagnostics().getFirst().message());
            }
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {
            "addi r1, r0, 32767 | 0", "addi r1, r0, 32768 | 1", "addi r1, r0, 0x8000 | 0", "addi r1, r0, 65536 | 1",
            "lw r1, 40000(r0) | 1", "sw 40000(r0), r1 | 1", "lw r1, 0X9C40(r0) | 0",
            "lhi r1, 40000 | 0", "ori r1, r0, 40000 | 0", "andi r1, r0, 40000 | 0", "xori r1, r0, 40000 | 0",
            "trap 40000 | 0"
        })
        @DisplayName("A decimal number that becomes negative in a signed field is reported")
        void signedField(final String instruction, final int warnings) {
            final var diagnostics = compile(".text\n" + instruction).diagnostics();
            assertEquals(warnings, diagnostics.size());
            assertTrue(diagnostics.stream().allMatch(d -> d.severity() == Diagnostic.Severity.WARNING));
        }

        @ParameterizedTest
        @CsvSource({ "0x7FF8, 0", "0x7FFC, 1", "0x18000, 1" })
        @DisplayName("A label address that does not fit into a signed field is truncated with a warning")
        void labelAddressTruncated(final String address, final int warnings) {
            // The instruction takes the first four bytes
            for (final var instruction : List.of("addi r1, r0, value", "lw r1, value(r0)", "sw value(r0), r1")) {
                final var compiled = compile("""
                        .data
                        .space %s
                        value: .word 42
                        .text
                        %s""".formatted(address, instruction));

                assertEquals(warnings, compiled.diagnostics().size(), instruction);
                assertTrue(compiled.diagnostics().stream().allMatch(d -> d.severity() == Diagnostic.Severity.WARNING
                        && d.message().contains("of label 'value' does not fit")));
            }
        }

        @Test
        @DisplayName("lhi and ori load a label address with more than 16 bits")
        void labelUpperHalf() throws InterruptedException {
            final var compiled = compile("""
                    .data
                    .space 0x18000
                    value: .word 42
                    .text
                    lhi r1, value
                    ori r1, r1, value
                    lw  r2, 0(r1)
                    trap 0""");

            final var cpu = new CPU(compiled.program().length);
            cpu.loadProgram(compiled.program());
            cpu.run();

            assertEquals(0x18010, cpu.getRegisters().read(1));
            assertEquals(42, cpu.getRegisters().read(2));
        }
    }

    @Nested
    @DisplayName("Integration")
    final class Integration {

        @Test
        @DisplayName("Example program compiles and runs correctly")
        void exampleProgram() throws InterruptedException {
            final var compiled = compile("""
                    .data
                    a:   .word 10
                    b:   .word 32
                    res: .word 0
                    .text
                    lw r1, a(r0)
                    lw r2, b(r0)
                    add r3, r1, r2
                    sw res(r0), r3
                    trap 0""");

            // Verify structure: 5 instructions (20 bytes) + 3 data words (12 bytes) = 32
            // bytes
            assertEquals(32, compiled.program().length);

            // Verify code section encoding (offsets 0–19, code-first layout)
            // a at 0x14 (20), b at 0x18 (24), res at 0x1C (28)
            assertEquals(0x8C010014, readWord(compiled.program(), 0)); // lw r1, 20(r0)
            assertEquals(0x8C020018, readWord(compiled.program(), 4)); // lw r2, 24(r0)
            assertEquals(0x00221820, readWord(compiled.program(), 8)); // add r3, r1, r2
            assertEquals(0xAC03001C, readWord(compiled.program(), 12)); // sw 28(r0), r3
            assertEquals(0xFC000000, readWord(compiled.program(), 16)); // trap 0

            // Run on CPU and verify results
            final var cpu = new CPU();
            cpu.loadProgram(compiled.program());
            cpu.run();

            assertTrue(cpu.isHalted());
            assertEquals(10, cpu.getRegisters().read(1));
            assertEquals(32, cpu.getRegisters().read(2));
            assertEquals(42, cpu.getRegisters().read(3));
        }

        @Test
        @DisplayName("Empty program compiles")
        void emptyProgram() {
            final var compiled = compile("");
            assertEquals(0, compiled.program().length);
        }

        @Test
        @DisplayName("ANDI/ORI/XORI zero-extend their immediates")
        void logicalImmediatesAreZeroExtended() throws InterruptedException {
            // All three instructions use an immediate with the sign bit set (0x8000).
            // Zero-extension must produce 0x00008000, NOT 0xFFFF8000.
            final var compiled = compile("""
                    .text
                    addi  r1, r0, -1
                    andi  r2, r1, 0x8000
                    ori   r3, r0, 0x8000
                    xori  r4, r1, 0x8000
                    trap  0""");

            final var cpu = new CPU(64);
            cpu.loadProgram(compiled.program());
            cpu.run();

            // r1 = 0xFFFFFFFF
            // r2 = 0xFFFFFFFF & 0x00008000 = 0x00008000
            assertEquals(0x00008000, cpu.getRegisters().read(2));
            // r3 = 0x00000000 | 0x00008000 = 0x00008000
            assertEquals(0x00008000, cpu.getRegisters().read(3));
            // r4 = 0xFFFFFFFF ^ 0x00008000 = 0xFFFF7FFF
            assertEquals(0xFFFF7FFF, cpu.getRegisters().read(4));
        }
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private static int readWord(final byte[] buf, final int offset) {
        return ((buf[offset] & 0xFF) << 24)
                | ((buf[offset + 1] & 0xFF) << 16)
                | ((buf[offset + 2] & 0xFF) << 8)
                | (buf[offset + 3] & 0xFF);
    }
}
