package name.ulbricht.dlx.ui.view.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.asm.TestPrograms;
import name.ulbricht.dlx.simulator.CPU;
import name.ulbricht.dlx.simulator.CycleListener;

@DisplayName("Pipeline view model")
final class PipelineViewModelTest {

    private static final String BUBBLE = "bubble";

    private CPU cpu;
    private PipelineViewModel viewModel;
    private byte[] program;

    @BeforeEach
    void setUp() {
        this.program = TestPrograms.compile("""
                .data
                value: .word 10
                .text
                lw   r1, value(r0)
                addi r2, r0, 7
                sw   value(r0), r2
                trap 0""").program();
        this.cpu = new CPU();
        this.cpu.loadProgram(this.program);
        this.viewModel = new PipelineViewModel(Runnable::run);
    }

    @Test
    @DisplayName("null uiExecutor is rejected")
    void nullUiExecutorRejected() {
        assertThrows(NullPointerException.class, () -> new PipelineViewModel(null));
    }

    @Nested
    @DisplayName("Stages")
    final class Stages {

        @BeforeEach
        void setProcessor() {
            PipelineViewModelTest.this.viewModel.processorProperty().set(PipelineViewModelTest.this.cpu);
        }

        @Test
        @DisplayName("stages without an instruction show a bubble")
        void bubbles() throws InterruptedException {
            step(1);
            assertEquals(List.of("LW R1, 16(R0)", BUBBLE, BUBBLE, BUBBLE, BUBBLE), instructions());
            assertEquals("", PipelineViewModelTest.this.viewModel.getExRd());
            assertEquals("", PipelineViewModelTest.this.viewModel.getMemRd());
            assertEquals("", PipelineViewModelTest.this.viewModel.getWbRd());
        }

        @Test
        @DisplayName("every instruction moves through the stages one by one")
        void instructionsMove() throws InterruptedException {
            step(5);
            assertEquals(List.of("0x0000000A", "TRAP", "STORE", "ADD", "LOAD"), instructions());
        }

        @Test
        @DisplayName("WB shows the loaded value of a load and the result of other instructions")
        void writeBackValue() throws InterruptedException {
            step(4);
            assertEquals("0x00000010", PipelineViewModelTest.this.viewModel.getMemAluResult());
            assertEquals("0x0000000A", PipelineViewModelTest.this.viewModel.getMemData());

            step(1);
            assertEquals("0x0000000A", PipelineViewModelTest.this.viewModel.getWbResult());
            assertEquals("R1", PipelineViewModelTest.this.viewModel.getWbRd());

            step(1);
            assertEquals("0x00000007", PipelineViewModelTest.this.viewModel.getWbResult());
            assertEquals("R2", PipelineViewModelTest.this.viewModel.getWbRd());
        }

        @Test
        @DisplayName("loading a program again empties all stages")
        void reload() throws InterruptedException {
            step(5);
            PipelineViewModelTest.this.cpu.loadProgram(PipelineViewModelTest.this.program);
            assertEquals(List.of(BUBBLE, BUBBLE, BUBBLE, BUBBLE, BUBBLE), instructions());
        }

        @Test
        @DisplayName("removing the processor clears all stages and the events are ignored")
        void removeProcessor() throws InterruptedException {
            step(5);
            PipelineViewModelTest.this.viewModel.processorProperty().set(null);
            step(1);
            assertEquals(List.of("", "", "", "", ""), instructions());
        }
    }

    @Test
    @DisplayName("a processor that is already at work is shown at once, only WB is unknown")
    void pausedProcessor() throws InterruptedException {
        step(4);
        this.viewModel.processorProperty().set(this.cpu);
        assertEquals("LOAD", this.viewModel.getMemInstruction());
        assertEquals("", this.viewModel.getWbInstruction());

        step(1);
        assertEquals("LOAD", this.viewModel.getWbInstruction());
    }

    @Test
    @DisplayName("events of a processor that is replaced while it finishes its cycle are ignored")
    void replacedDuringCycle() throws InterruptedException {
        // Is notified before the view model, which therefore gets the event after the change
        this.cpu.addCycleListener(cycle -> {
            if (cycle.state() == CycleListener.CycleState.END) {
                this.viewModel.processorProperty().set(new CPU());
            }
        });
        this.viewModel.processorProperty().set(this.cpu);

        step(1);

        assertEquals(List.of("", "", "", "", ""), instructions());
    }

    private void step(final int count) throws InterruptedException {
        for (var i = 0; i < count; i++) {
            this.cpu.step();
        }
    }

    private List<String> instructions() {
        return List.of(this.viewModel.getIfInstruction(), this.viewModel.getIdInstruction(),
                this.viewModel.getExInstruction(), this.viewModel.getMemInstruction(),
                this.viewModel.getWbInstruction());
    }
}
