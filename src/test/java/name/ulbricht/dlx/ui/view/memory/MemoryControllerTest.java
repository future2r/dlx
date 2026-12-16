package name.ulbricht.dlx.ui.view.memory;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import javafx.beans.property.SimpleObjectProperty;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.simulator.CPU;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.view.Views;

@SuppressWarnings("static-method")
@DisplayName("Memory controller")
final class MemoryControllerTest {

    @Test
    @DisplayName("follows the active processor until it is disposed")
    void dispose() throws Exception {
        final var cpu = new CPU();
        FxToolkit.run(() -> {
            final var controller = Views.<MemoryController>loadController(MemoryView.class,
                    type -> type == MemoryController.class
                            ? new MemoryController(new SimpleObjectProperty<>(cpu))
                            : null);
            assertSame(cpu, controller.getViewModel().processorProperty().get());

            controller.dispose();

            // Without a processor the view model listens to none
            assertNull(controller.getViewModel().processorProperty().get());
        });
    }
}
