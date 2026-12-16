package name.ulbricht.dlx.ui.view.pipeline;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import javafx.beans.property.SimpleObjectProperty;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.simulator.CPU;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.view.Views;

@SuppressWarnings("static-method")
@DisplayName("Pipeline controller")
final class PipelineControllerTest {

    @Test
    @DisplayName("follows the active processor until it is disposed")
    void dispose() throws Exception {
        final var cpu = new CPU();
        FxToolkit.run(() -> {
            final var controller = Views.<PipelineController>loadController(PipelineView.class,
                    type -> type == PipelineController.class
                            ? new PipelineController(new SimpleObjectProperty<>(cpu))
                            : null);
            assertSame(cpu, controller.getViewModel().processorProperty().get());

            controller.dispose();

            // Without a processor the view model listens to none
            assertNull(controller.getViewModel().processorProperty().get());
        });
    }
}
