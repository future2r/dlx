package name.ulbricht.dlx.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import name.ulbricht.dlx.asm.TestPrograms;
import name.ulbricht.dlx.simulator.CPU;

@DisplayName("Trap handler")
final class TrapHandlerTest {

    @Nested
    @DisplayName("CPU integration")
    final class CpuIntegration {

        @Test
        @DisplayName("trap 1 prints an integer")
        void printInteger() throws InterruptedException {
            final var result = runProgram("""
                    .text
                    addi r4, r0, 42
                    trap 1
                    trap 0""");

            assertTrue(result.cpu().isHalted());
            assertEquals("42", result.console().snapshot());
        }

        @Test
        @DisplayName("trap 2 prints a character")
        void printCharacter() throws InterruptedException {
            final var result = runProgram("""
                    .text
                    addi r4, r0, 65
                    trap 2
                    trap 0""");

            assertTrue(result.cpu().isHalted());
            assertEquals("A", result.console().snapshot());
        }

        @Test
        @DisplayName("trap 3 prints a null-terminated string")
        void printString() throws InterruptedException {
            final var result = runProgram("""
                    .data
                    .word 0
                    msg: .asciiz "Hello"
                    .text
                    addi r4, r0, msg
                    trap 3
                    trap 0""");

            assertTrue(result.cpu().isHalted());
            assertEquals("Hello", result.console().snapshot());
        }

        @Test
        @DisplayName("trap 3 prints characters outside of ASCII")
        void printUnicodeString() throws InterruptedException {
            final var result = runProgram("""
                    .data
                    msg: .asciiz "Grüße → Ω"
                    .text
                    addi r4, r0, msg
                    trap 3
                    trap 0""");

            assertEquals("Grüße → Ω", result.console().snapshot());
        }

        @ParameterizedTest
        @CsvSource({ "0x0001, 0xF600, \uD83D\uDE00", "0x0000, 0x20AC, €", "0xFFFF, 0x0041, A" })
        @DisplayName("trap 2 prints any Unicode character, of other values the lower half")
        void printUnicodeCharacter(final String upper, final String lower, final String expected)
                throws InterruptedException {
            final var result = runProgram("""
                    .text
                    lhi r4, %s
                    ori r4, r4, %s
                    trap 2
                    trap 0""".formatted(upper, lower));

            assertEquals(expected, result.console().snapshot());
        }

        @Test
        @DisplayName("trap 1 prints the sign, an unknown trap prints nothing")
        void printNegativeInteger() throws InterruptedException {
            final var result = runProgram("""
                    .text
                    addi r4, r0, -42
                    trap 1
                    trap 99
                    trap 0""");

            assertTrue(result.cpu().isHalted());
            assertEquals("-42", result.console().snapshot());
        }

        @Test
        @DisplayName("a string without an end aborts the program and prints nothing")
        void unterminatedString() {
            final var program = TestPrograms.compile("""
                    .text
                    addi r4, r0, 60
                    lhi  r1, 0x4141
                    sw   60(r0), r1
                    sb   62(r0), r4
                    sb   63(r0), r4
                    trap 3
                    trap 0""").program();
            final var console = new Console();
            final var cpu = new CPU(64);
            cpu.addTrapListener(new TrapHandler(console));
            cpu.loadProgram(program);

            assertThrows(IllegalArgumentException.class, cpu::run);

            assertEquals("", console.snapshot());
        }

        @Test
        @DisplayName("trap 0 halts without writing to the console")
        void haltOnly() throws InterruptedException {
            final var result = runProgram("""
                    .text
                    trap 0""");

            assertTrue(result.cpu().isHalted());
            assertEquals("", result.console().snapshot());
        }
    }

    private static ExecutionResult runProgram(final String source) throws InterruptedException {
        final var compiled = TestPrograms.compile(source);
        final var console = new Console();
        final var cpu = new CPU();
        cpu.addTrapListener(new TrapHandler(console));
        cpu.loadProgram(compiled.program());
        cpu.run();
        return new ExecutionResult(cpu, console);
    }

    private record ExecutionResult(CPU cpu, Console console) {
    }
}
