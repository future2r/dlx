package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.List;

import javafx.event.Event;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Tab;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.util.TextPosition;

@DisplayName("Closing programs")
final class CloseProgramTest extends MainWindowTestBase {

    @ParameterizedTest
    @CsvSource({ "NO, 1", "CANCEL_CLOSE, 2" })
    @DisplayName("closing the active tab asks for changes and leaves the other one")
    void closeTab(final ButtonBar.ButtonData answer, final int remaining) throws Exception {
        final var window = open("main.s", ".text\n");
        window.fire("main.menu.file.new.text");
        FxToolkit.run(() -> {
            type(editor(window), CHANGED);
            answerDialog(answer);
            window.menuItem("main.menu.file.close.text").fire();
            assertEquals(remaining, window.controller().getEditorTabs().getEditors().size());
        });
    }

    @Test
    @DisplayName("the editor below a closed tab keeps its position")
    void closeKeepsPosition() throws Exception {
        final var window = open("main.s", ".text\ntrap 0\n");
        final var position = new TextPosition(1, 3);
        FxToolkit.run(() -> {
            assertEquals(new TextPosition(0, 0), editor(window).getEditPosition());
            editor(window).showEditPosition(position);
        });
        window.fire("main.menu.file.new.text");
        window.fire("main.menu.file.close.text");
        FxToolkit.run(() -> { });
        FxToolkit.run(() -> assertEquals(position, editor(window).getEditPosition()));
    }

    @Test
    @DisplayName("the last tab can be closed, then there is nothing to close")
    void closeLastTab() throws Exception {
        final var window = open("main.s", ".text\n");
        window.fire("main.menu.file.close.text");
        assertEquals(List.of(), window.controller().getEditorTabs().getEditors());
        assertFalse(window.isEnabled("main.menu.file.close.text"));
    }

    @ParameterizedTest
    @CsvSource({ "YES, true, true", "NO, true, false", "CANCEL_CLOSE, false, false" })
    @DisplayName("closing a changed program saves it, discards the change or is cancelled")
    void unsavedChange(final ButtonBar.ButtonData answer, final boolean closes, final boolean saves)
            throws Exception {
        final var window = open("main.s", ".text\n");
        edit(window);

        FxToolkit.run(() -> {
            answerDialog(answer);
            final var event = new Event(Tab.TAB_CLOSE_REQUEST_EVENT);
            editorTab(window).getOnCloseRequest().handle(event);
            assertEquals(Boolean.valueOf(!closes), Boolean.valueOf(event.isConsumed()));
        });

        assertEquals(saves ? CHANGED : ".text\n", Files.readString(dir().resolve("main.s")));
    }

    @Test
    @DisplayName("the window stays open if a changed program is not saved")
    void unsavedChangeOnExit() throws Exception {
        final var window = open("main.s", ".text\n");
        FxToolkit.run(() -> assertFalse(closeRequest(window).isConsumed()));
        edit(window);

        FxToolkit.run(() -> {
            answerDialog(ButtonBar.ButtonData.CANCEL_CLOSE);
            assertTrue(closeRequest(window).isConsumed());
        });
    }

    @Test
    @DisplayName("the window closes without saving if the changes are discarded")
    void discardChangeOnExit() throws Exception {
        final var window = open("main.s", ".text\n");
        edit(window);

        FxToolkit.run(() -> {
            answerDialog(ButtonBar.ButtonData.NO);
            assertFalse(closeRequest(window).isConsumed());
        });

        assertEquals(".text\n", Files.readString(dir().resolve("main.s")));
    }

    @Test
    @DisplayName("closing right after returning to the window asks about the source of a deleted file")
    void closeDuringCheck() throws Exception {
        final var window = open("main.s", ".text\n");
        Files.delete(dir().resolve("main.s"));

        FxToolkit.run(() -> {
            window.controller().getEditorTabs().checkFiles();
            answerDialog(ButtonBar.ButtonData.CANCEL_CLOSE);
            assertTrue(closeRequest(window).isConsumed());
        });
    }

    @ParameterizedTest
    @CsvSource({ "OK_DONE, false", "CANCEL_CLOSE, true" })
    @DisplayName("a program whose file does not answer is closed only after a question")
    void closeUnchecked(final ButtonBar.ButtonData answer, final boolean staysOpen) throws Exception {
        final var window = open("main.s", ".text\n");

        FxToolkit.run(() -> {
            editor(window).getViewModel().checkFile(_ -> { }, Runnable::run);
            answerDialog(answer);
            assertEquals(Boolean.valueOf(staysOpen), Boolean.valueOf(closeRequest(window).isConsumed()));
        });
    }
}
