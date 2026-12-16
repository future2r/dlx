package name.ulbricht.dlx.simulator;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.dlx.asm.TestPrograms;

@SuppressWarnings("static-method")
@DisplayName("Control flow")
final class ControlFlowTest {

    private static final int MAX_CYCLES = 1000;

    @Nested
    @DisplayName("Branches and jumps")
    final class BranchesAndJumps {

        @ParameterizedTest
        @CsvSource({ "beqz, 0, 1", "beqz, 5, 3", "bnez, 5, 1", "bnez, 0, 3" })
        @DisplayName("a branch skips the following instructions only when it is taken")
        void branch(final String mnemonic, final int value, final int expected) throws InterruptedException {
            final var cpu = run("""
                    .text
                    addi r1, r0, %d
                    %s   r1, skip
                    addi r2, r2, 1
                    addi r2, r2, 1
                    skip: addi r2, r2, 1
                    trap 0""".formatted(Integer.valueOf(value), mnemonic));

            assertEquals(expected, cpu.getRegisters().read(2));
        }

        @Test
        @DisplayName("jal stores the return address and jr returns to it")
        void callAndReturn() throws InterruptedException {
            final var cpu = run("""
                    .text
                    jal  proc
                    addi r2, r2, 10
                    trap 0
                    proc: addi r2, r0, 1
                    jr   r31""");

            assertEquals(11, cpu.getRegisters().read(2));
            assertEquals(4, cpu.getRegisters().read(31));
        }

        @Test
        @DisplayName("jalr jumps to the address in a register and stores the return address")
        void jumpAndLinkRegister() throws InterruptedException {
            final var cpu = run("""
                    .text
                    addi r1, r0, proc
                    jalr r1
                    addi r2, r2, 10
                    trap 0
                    proc: addi r2, r0, 1
                    jr   r31""");

            assertEquals(11, cpu.getRegisters().read(2));
            assertEquals(8, cpu.getRegisters().read(31));
        }

        @ParameterizedTest
        @ValueSource(strings = { "j end", "jr r1", "beqz r0, end" })
        @DisplayName("data behind a taken jump is fetched but never decoded")
        void dataBehindJump(final String jump) throws InterruptedException {
            final var cpu = run("""
                    .data
                    .word 0x7C000000 ; unknown operation code
                    .text
                    addi r1, r0, end
                    j start
                    end: trap 0
                    start: %s""".formatted(jump));

            assertTrue(cpu.isHalted());
        }
    }

    @Nested
    @DisplayName("End of memory")
    final class EndOfMemory {

        @ParameterizedTest
        @ValueSource(strings = { "trap 0", "j start", "beqz r0, start" })
        @DisplayName("the last word of the memory can hold an instruction that ends the sequence")
        void lastWord(final String last) throws InterruptedException {
            final var program = TestPrograms.compile("""
                    .text
                    j main
                    start: trap 0
                    main: addi r1, r0, 1
                    %s""".formatted(last)).program();
            final var cpu = new CPU(program.length);
            cpu.loadProgram(program);
            cpu.run(MAX_CYCLES);

            assertTrue(cpu.isHalted());
        }

        @Test
        @DisplayName("running past the end of the memory fails")
        void runningPastTheEnd() {
            final var program = TestPrograms.compile("""
                    .text
                    addi r1, r0, 1
                    addi r1, r0, 2""").program();
            final var cpu = new CPU(program.length);
            cpu.loadProgram(program);

            assertThrows(IllegalArgumentException.class, () -> cpu.run(MAX_CYCLES));
        }
    }

    @Nested
    @DisplayName("Halting and loading")
    final class HaltingAndLoading {

        @ParameterizedTest
        @ValueSource(strings = { "lw r1, 2(r0)", "sh 1(r0), r0", "addi r1, r0, 6\njr r1" })
        @DisplayName("an unaligned access aborts the program")
        void unalignedAccess(final String instructions) {
            final var exception = assertThrows(IllegalArgumentException.class,
                    () -> ControlFlowTest.run(".text\n" + instructions + "\ntrap 0"));
            assertTrue(exception.getMessage().startsWith("Unaligned memory access"), exception::getMessage);
        }

        @Test
        @DisplayName("loading a program sets the registers to zero and reports the changed ones")
        void registersCleared() throws InterruptedException {
            final var cpu = ControlFlowTest.run(".text\naddi r3, r0, 42\ntrap 0");
            assertEquals(42, cpu.getRegisters().snapshot()[3]);
            final var accesses = new ArrayList<RegisterAccessListener.RegisterAccess>();
            cpu.getRegisters().addAccessListener(accesses::add);

            cpu.loadProgram(TestPrograms.compile(".text\ntrap 0").program());

            assertEquals(0, cpu.getRegisters().snapshot()[3]);
            assertEquals(List.of(new RegisterAccessListener.RegisterAccess(Access.WRITE, 3, 0)), accesses);
        }

        @Test
        @DisplayName("the last END event tells that the processor is halted")
        void lastEventIsHalted() throws InterruptedException {
            final var halted = new ArrayList<Boolean>();
            final var cpu = new CPU();
            cpu.loadProgram(TestPrograms.compile(".text\ntrap 0").program());
            cpu.addCycleListener(cycle -> {
                if (cycle.state() == CycleListener.CycleState.END) {
                    halted.add(Boolean.valueOf(cycle.halted()));
                }
            });
            cpu.run(MAX_CYCLES);

            assertTrue(halted.removeLast().booleanValue());
            assertFalse(halted.contains(Boolean.TRUE));
        }

        @Test
        @DisplayName("trap 0 does not notify trap listeners, other traps do")
        void trapListeners() throws InterruptedException {
            final var traps = new ArrayList<Integer>();
            final var cpu = new CPU();
            cpu.loadProgram(TestPrograms.compile(".text\ntrap 7\ntrap 0").program());
            cpu.addTrapListener(event -> traps.add(Integer.valueOf(event.trapNumber())));
            cpu.run(MAX_CYCLES);

            assertEquals("[7]", traps.toString());
        }

        @Test
        @DisplayName("a program that does not fit into the memory leaves the processor unchanged")
        void tooLargeProgram() throws InterruptedException {
            final var program = TestPrograms.compile(".text\naddi r1, r0, 1\naddi r1, r0, 2\ntrap 0").program();
            final var cpu = new CPU(program.length);
            cpu.loadProgram(program);
            cpu.step();
            cpu.step();
            final var pipeline = cpu.getPipelineSnapshot();

            assertThrows(IllegalArgumentException.class, () -> cpu.loadProgram(new byte[program.length + 1]));

            assertEquals(2, cpu.getCycles());
            assertEquals(8, cpu.getProgramCounter());
            assertEquals(pipeline, cpu.getPipelineSnapshot());
            assertArrayEquals(program, cpu.getMemory().snapshot());
        }

        @Test
        @DisplayName("the cycle limit stops a program that does not halt")
        void cycleLimit() {
            final var cpu = new CPU();
            cpu.loadProgram(TestPrograms.compile(".text\nloop: j loop").program());

            assertThrows(IllegalStateException.class, () -> cpu.run(50));
            assertEquals(50, cpu.getCycles());
        }
    }

    @Nested
    @DisplayName("Load-use hazards")
    final class LoadUseHazards {

        @ParameterizedTest
        @CsvSource({ "'beqz r1, done', 1", "'bnez r1, done', 0", "'jr r1', 0" })
        @DisplayName("a branch or jump directly after the load uses the loaded value")
        void branchAfterLoad(final String instruction, final int expected) throws InterruptedException {
            // The loaded value 12 is the address of the last instruction
            final var cpu = run("""
                    .text
                    lw   r1, target(r0)
                    %s
                    addi r2, r0, 1
                    done: trap 0
                    .data
                    target: .word 12""".formatted(instruction));

            assertEquals(expected, cpu.getRegisters().read(2));
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', textBlock = """
                addi r2, r1, 5     | 1
                add  r2, r3, r1    | 1
                sw   0(r3), r1     | 1
                sb   0(r1), r3     | 1
                addi r1, r3, 5     | 0
                lw   r1, 0(r3)     | 0
                lhi  r1, 5         | 0
                add  r1, r3, r4    | 0
                """)
        @DisplayName("only an instruction that reads the loaded register waits")
        void stalls(final String instruction, final int stalls) throws InterruptedException {
            final var cpu = run("""
                    .data
                    value: .word 64
                    .text
                    lw r1, value(r0)
                    %s
                    trap 0""".formatted(instruction));

            // The first instruction needs 3 cycles to reach EX, the others follow one by one
            assertEquals(3 + 3 + stalls, cpu.getCycles());
        }

        @Test
        @DisplayName("the distance of a jump is no source register")
        void jumpDistance() throws InterruptedException {
            final var source = """
                    .text
                    j start
                    end: trap 0
                    start: lw %s, 0(r0)
                    j end""";

            // All upper bits of a short distance backwards are set, like those of R31
            assertEquals(run(source.formatted("r30")).getCycles(), run(source.formatted("r31")).getCycles());
        }
    }

    private static CPU run(final String source) throws InterruptedException {
        final var cpu = new CPU();
        cpu.loadProgram(TestPrograms.compile(source).program());
        cpu.run(MAX_CYCLES);
        return cpu;
    }
}
