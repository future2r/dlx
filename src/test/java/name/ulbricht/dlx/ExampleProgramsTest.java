package name.ulbricht.dlx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.asm.TestPrograms;
import name.ulbricht.dlx.service.Console;
import name.ulbricht.dlx.service.TrapHandler;
import name.ulbricht.dlx.simulator.CPU;

/// Compiles and runs the programs in `assets/examples`.
@DisplayName("Example programs")
final class ExampleProgramsTest {

    private static final int MAX_CYCLES = 1000;

    private Console console;
    private CPU cpu;

    @BeforeEach
    void setUp() {
        this.console = new Console();
        this.cpu = new CPU();
        this.cpu.addTrapListener(new TrapHandler(this.console));
    }

    @Nested
    @DisplayName("Programs that end")
    final class Ending {

        @Test
        @DisplayName("hello.s prints its message")
        void hello() throws IOException, InterruptedException {
            run("hello.s");
            assertEquals("Hello World!\n", ExampleProgramsTest.this.console.snapshot());
        }

        @Test
        @DisplayName("include_main.s prints the message of the included file")
        void include() throws IOException, InterruptedException {
            run("include_main.s");
            assertEquals("Hello from an included file!\n", ExampleProgramsTest.this.console.snapshot());
        }

        @Test
        @DisplayName("uppercase.s prints the original and the converted text")
        void uppercase() throws IOException, InterruptedException {
            run("uppercase.s");
            assertEquals("Hello World!HELLO WORLD!", ExampleProgramsTest.this.console.snapshot());
        }

        @Test
        @DisplayName("memcopy.s copies the string behind the source")
        void memcopy() throws IOException, InterruptedException {
            run("memcopy.s");

            final var text = new String(ExampleProgramsTest.this.cpu.getMemory().snapshot(),
                    StandardCharsets.ISO_8859_1);
            final var source = text.indexOf("DLX Simulator\0");
            assertTrue(source > 0);
            assertTrue(text.indexOf("DLX Simulator\0", source + 1) > source);
        }

        private void run(final String fileName) throws IOException, InterruptedException {
            ExampleProgramsTest.this.cpu.loadProgram(TestPrograms.compileExample(fileName).program());
            ExampleProgramsTest.this.cpu.run(MAX_CYCLES);
        }
    }

    @Test
    @DisplayName("infinite.s counts without ever ending")
    void infinite() throws IOException, InterruptedException {
        final var program = TestPrograms.compileExample("infinite.s").program();
        this.cpu.loadProgram(program);

        for (var cycle = 0; cycle < MAX_CYCLES; cycle++) {
            this.cpu.step();
        }

        assertFalse(this.cpu.isHalted());
        assertTrue(this.cpu.getMemory().loadWord(program.length - 4) > 100);
    }
}
