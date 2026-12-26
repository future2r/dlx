package name.ulbricht.dlx.ui.view.quickopen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import javafx.scene.control.ButtonType;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.ui.FxToolkit;

@SuppressWarnings("static-method")
@DisplayName("Quick open view")
final class QuickOpenViewTest {

    @Test
    @DisplayName("the best match is selected, and the arrow keys in the text field select another one")
    void selection() throws Exception {
        FxToolkit.run(() -> {
            final var files = List.of(Path.of("domain.s").toAbsolutePath(), Path.of("main.s").toAbsolutePath());
            final var dialog = QuickOpenView.dialog(null, null, files);
            final var pane = dialog.getDialogPane();
            final var query = (TextField) pane.getContent().lookup("#queryField");
            final var list = (ListView<?>) pane.getContent().lookup("#filesListView");
            final var converter = dialog.getResultConverter();
            assertEquals(files.getFirst(), converter.call(ButtonType.OK));

            query.setText("ma");
            assertEquals(files.getLast(), converter.call(ButtonType.OK));
            press(query, KeyCode.UP);
            assertEquals(0, list.getSelectionModel().getSelectedIndex());
            press(query, KeyCode.DOWN);
            press(query, KeyCode.DOWN);
            assertEquals(files.getFirst(), converter.call(ButtonType.OK));
            assertEquals(null, converter.call(ButtonType.CANCEL));

            query.setText("nothing");
            assertTrue(pane.lookupButton(ButtonType.OK).isDisabled());
            assertEquals(null, converter.call(ButtonType.OK));
        });
    }

    private static void press(final TextField field, final KeyCode key) {
        field.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
    }
}
