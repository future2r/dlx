package name.ulbricht.dlx.ui.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.stage.Screen;
import javafx.stage.Stage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.config.StageState;
import name.ulbricht.dlx.ui.FxToolkit;

@SuppressWarnings("static-method")
@DisplayName("Stage state")
final class StagesTest {

    @Test
    @DisplayName("position and size are restored")
    void normal() throws Exception {
        final var bounds = FxToolkit.call(() -> Screen.getPrimary().getBounds());
        final var state = StageState.ofNormal((int) bounds.getMinX() + 10, (int) bounds.getMinY() + 20, 300, 200);

        assertEquals(state, restored(state));
    }

    @Test
    @DisplayName("a position outside of all screens is not restored, but the size is")
    void missingScreen() throws Exception {
        final var stage = FxToolkit.call(() -> {
            final var newStage = new Stage();
            Stages.restoreStageState(newStage, StageState.ofNormal(1_000_000, 1_000_000, 300, 200));
            return newStage;
        });

        assertTrue(Double.isNaN(stage.getX()));
        assertTrue(Double.isNaN(stage.getY()));
        assertEquals(300, stage.getWidth());
        assertEquals(200, stage.getHeight());
    }

    @Test
    @DisplayName("a maximized stage is restored")
    void maximized() throws Exception {
        assertEquals(StageState.ofMaximized(), restored(StageState.ofMaximized()));
    }

    private static StageState restored(final StageState state) throws Exception {
        return FxToolkit.call(() -> {
            final var stage = new Stage();
            Stages.restoreStageState(stage, state);
            return Stages.getStageState(stage);
        });
    }
}
