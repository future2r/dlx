package name.ulbricht.dlx.simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.TreeSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import name.ulbricht.dlx.asm.TestPrograms;

/// Runs every instruction that calculates or moves a value from its source text to
/// its result. Jumps, branches and traps are part of [ControlFlowTest].
@SuppressWarnings("static-method")
@DisplayName("Instruction set")
final class InstructionSetTest {

    /// The registers r1 = -8, r2 = 3 and r5 = 3 are set before each instruction, the
    /// result is expected in r4.
    private static final String PROGRAM = """
            .data
            value: .word 0x8182F3F4
            .text
            addi r1, r0, -8
            addi r2, r0, 3
            addi r5, r0, 3
            %s
            trap 0""";

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            add   r4, r1, r2      | -5
            addu  r4, r1, r2      | -5
            addi  r4, r1, -1      | -9
            addui r4, r1, 10      | 2
            sub   r4, r1, r2      | -11
            subu  r4, r2, r1      | 11
            subi  r4, r1, 2       | -10
            subui r4, r2, -2      | 5
            and   r4, r1, r2      | 0
            andi  r4, r1, 0xFFFF  | 65528
            or    r4, r1, r2      | -5
            ori   r4, r2, 0x8000  | 32771
            xor   r4, r1, r2      | -5
            xor   r4, r2, r5      | 0
            xori  r4, r2, 1       | 2
            lhi   r4, 1           | 65536
            sll   r4, r1, r2      | -64
            slli  r4, r1, 1       | -16
            srl   r4, r1, r2      | 536870911
            srli  r4, r1, 28      | 15
            sra   r4, r1, r2      | -1
            srai  r4, r1, 1       | -4
            slt   r4, r1, r2      | 1
            slt   r4, r2, r5      | 0
            slti  r4, r2, 3       | 0
            slti  r4, r2, 4       | 1
            sgt   r4, r2, r1      | 1
            sgt   r4, r2, r5      | 0
            sgti  r4, r2, 3       | 0
            sgti  r4, r2, 2       | 1
            sle   r4, r2, r5      | 1
            sle   r4, r2, r1      | 0
            slei  r4, r2, 3       | 1
            slei  r4, r2, 2       | 0
            sge   r4, r2, r5      | 1
            sge   r4, r1, r2      | 0
            sgei  r4, r2, 3       | 1
            sgei  r4, r2, 4       | 0
            seq   r4, r2, r5      | 1
            seq   r4, r1, r2      | 0
            seqi  r4, r2, 3       | 1
            seqi  r4, r2, 4       | 0
            sne   r4, r1, r2      | 1
            sne   r4, r2, r5      | 0
            snei  r4, r2, 4       | 1
            snei  r4, r2, 3       | 0
            lb    r4, value(r0)   | -127
            lbu   r4, value(r0)   | 129
            lh    r4, value(r0)   | -32382
            lhu   r4, value(r0)   | 33154
            lw    r4, value(r0)   | -2122124300
            """)
    @DisplayName("an instruction calculates or loads the expected value")
    void result(final String instruction, final int expected) throws InterruptedException {
        assertEquals(expected, run(instruction).getRegisters().read(4));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            sb value(r0), r1 | F882F3F4
            sh value(r0), r1 | FFF8F3F4
            sw value(r0), r1 | FFFFFFF8
            """)
    @DisplayName("a store changes only the bytes of its width")
    void store(final String instruction, final String expected) throws InterruptedException {
        // The data follows the five instructions
        assertEquals(Integer.parseUnsignedInt(expected, 16), run(instruction).getMemory().loadWord(20));
    }

    @Test
    @DisplayName("only the source registers of an instruction are reported as read")
    void reportedReads() throws InterruptedException {
        final var cpu = new CPU();
        cpu.loadProgram(TestPrograms.compile("""
                .text
                addi r4, r1, 5
                lhi  r4, 5
                sw   64(r2), r3
                add  r4, r5, r6
                trap 0""").program());
        final var reads = new TreeSet<Integer>();
        cpu.getRegisters().addAccessListener(access -> {
            if (access.type() == Access.READ) {
                reads.add(Integer.valueOf(access.index()));
            }
        });

        cpu.run();

        assertEquals("[1, 2, 3, 5, 6]", reads.toString());
    }

    private static CPU run(final String instruction) throws InterruptedException {
        final var cpu = new CPU();
        cpu.loadProgram(TestPrograms.compile(PROGRAM.formatted(instruction)).program());
        cpu.run(100);
        return cpu;
    }
}
