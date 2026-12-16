package name.ulbricht.dlx.ui.view.console;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javafx.scene.control.TextArea;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.view.ViewServices;

@SuppressWarnings("static-method")
@DisplayName("Console view")
final class ConsoleViewTest {

    @Test
    @DisplayName("shows existing and new output with the caret at its end, until it is cleared")
    void output() throws Exception {
        final var console = ViewServices.console();
        console.clear();
        console.append("a");
        final var view = FxToolkit.call(ConsoleView::load);
        final var textArea = FxToolkit.call(() -> (TextArea) view.getRoot().lookup("#consoleTextArea"));

        console.append("b\n");
        console.append("c");
        FxToolkit.run(() -> {
            assertEquals("ab\nc", textArea.getText());
            assertEquals(4, textArea.getCaretPosition());
        });

        console.clear();
        console.append("d");
        FxToolkit.run(() -> {
            assertEquals("d", textArea.getText());
            view.dispose();
        });
    }
}
