package name.ulbricht.dlx.ui.view.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import jfx.incubator.scene.control.richtext.CodeArea;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.ui.FxToolkit;

@SuppressWarnings("static-method")
@DisplayName("Problem tip")
final class ProblemTipTest {

    @Test
    @DisplayName("shows the messages of the character under the mouse, but nothing behind the line")
    void mouse() throws Exception {
        final var area = FxToolkit.call(CodeArea::new);
        final var stage = FxToolkit.call(() -> {
            area.setText("nop\n\nadd");
            final var newStage = new Stage();
            newStage.setScene(new Scene(area, 400, 300));
            newStage.show();
            area.applyCss();
            area.layout();
            return newStage;
        });
        FxToolkit.run(() -> { });
        FxToolkit.run(() -> {
            final var tip = new ProblemTip(area, (line, column) -> line == 0 && column < 2 ? "" : line + ":" + column);
            final var text = area.lookupAll("Text").stream().filter(Text.class::isInstance).map(Text.class::cast)
                    .filter(node -> "nop".equals(node.getText())).findFirst().orElseThrow();
            final var bounds = text.localToScreen(text.getBoundsInLocal());
            final var width = bounds.getWidth() / 3;
            final var y = bounds.getCenterY();

            move(area, bounds.getMinX() + width / 4, y);
            assertEquals("", tip.getText());
            move(area, bounds.getMinX() + 2.25 * width, y);
            assertEquals("0:2", tip.getText());
            move(area, bounds.getMinX() + 2.75 * width, y);
            assertEquals("0:2", tip.getText());
            move(area, bounds.getMinX() + 5 * width, y);
            assertEquals("", tip.getText());
            move(area, bounds.getMinX() + width / 4, y + bounds.getHeight());
            assertEquals("", tip.getText());

            move(area, bounds.getMinX() + 2.25 * width, y);
            tip.hide();
            assertEquals("", tip.getText());
        });
        FxToolkit.run(stage::close);
    }

    private static void move(final CodeArea area, final double screenX, final double screenY) {
        final var point = area.screenToLocal(screenX, screenY);
        Event.fireEvent(area, new MouseEvent(MouseEvent.MOUSE_MOVED, point.getX(), point.getY(), screenX, screenY,
                MouseButton.NONE, 0, false, false, false, false, false, false, false, false, false, false,
                new PickResult(area, point.getX(), point.getY())));
    }
}
