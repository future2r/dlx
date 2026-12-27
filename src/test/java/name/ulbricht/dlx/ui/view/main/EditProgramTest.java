package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Window;

import jfx.incubator.scene.control.richtext.CodeArea;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.asm.lexer.Lexer;
import name.ulbricht.dlx.asm.linker.Linker;
import name.ulbricht.dlx.asm.parser.Parser;
import name.ulbricht.dlx.config.EditorFont;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.editor.EditorView;
import name.ulbricht.dlx.util.TextPosition;

@DisplayName("Editing programs")
final class EditProgramTest extends MainWindowTestBase {

    @Test
    @DisplayName("keys and the mouse wheel change the font size of all editors")
    void zoom() throws Exception {
        final var window = open("main.s", ".text\n");
        final var size = EditorFont.DEFAULT.size();
        replaceCharacterKey(window);
        try {
            window.fire("main.menu.file.new.text");
            FxToolkit.run(() -> press(window.scene().getRoot(), KeyCode.ADD, true, false));
            assertFontSize(size + 1, window);
            window.fire("main.menu.view.increaseFontSize.text");
            assertFontSize(size + 2, window);
            FxToolkit.run(() -> press(window.scene().getRoot(), KeyCode.SUBTRACT, true, false));
            window.fire("main.menu.view.decreaseFontSize.text");
            assertFontSize(size, window);

            FxToolkit.run(() -> scroll(window, 25, true));
            assertFontSize(size, window);
            FxToolkit.run(() -> scroll(window, 25, true));
            assertFontSize(size + 1, window);
            FxToolkit.run(() -> scroll(window, 25, true));
            FxToolkit.run(() -> scroll(window, -25, true));
            FxToolkit.run(() -> scroll(window, 400, false));
            FxToolkit.run(() -> scroll(window, -25, true));
            assertFontSize(size + 1, window);

            FxToolkit.run(() -> press(window.scene().getRoot(), KeyCode.NUMPAD0, true, false));
            assertFontSize(size, window);
        } finally {
            ViewServices.userPreferences().putEditorFont(EditorFont.DEFAULT);
        }
    }

    @Test
    @DisplayName("the menu formats the program, and saving does it only if the user prefers that")
    void format() throws Exception {
        final var file = dir().resolve("main.s");
        final var window = open("main.s", ".text\n");
        edit(window);
        window.fire(SAVE);
        assertEquals(CHANGED, Files.readString(file));

        window.fire("main.menu.edit.format.text");
        final var formatted = FxToolkit.call(() -> editor(window).getViewModel().getSource());
        assertEquals("        .text\n        trap    0\n", formatted);

        ViewServices.userPreferences().putFormatOnSave(true);
        FxToolkit.run(() -> type(editor(window), CHANGED + "nop\n"));
        window.fire(SAVE);
        assertEquals(formatted + "        nop\n", Files.readString(file));
        assertFalse(window.isEnabled(SAVE));
    }

    @Test
    @DisplayName("the keys for lines change the source only in the editor")
    void lineKeys() throws Exception {
        final var window = open("main.s", ".text\ntrap 0\n");
        replaceCharacterKey(window);
        window.fire("main.menu.edit.find.text");
        FxToolkit.run(() -> {
            final var area = (CodeArea) editor(window).getRoot().getChildrenUnmodifiable().getFirst();
            press(editor(window).getRoot().lookup("#queryField"), KeyCode.D, true, false);
            assertEquals(".text\ntrap 0\n", area.getText());

            press(area, KeyCode.D, true, false);
            assertEquals(".text\n.text\ntrap 0\n", area.getText());
            press(area, KeyCode.DOWN, false, true);
            assertEquals(".text\ntrap 0\n.text\n", area.getText());
            press(area, KeyCode.UP, false, true);
            press(area, KeyCode.UP, false, true);
            assertEquals(".text\n.text\ntrap 0\n", area.getText());
        });
        window.fire("main.menu.edit.deleteLines.text");
        window.fire("main.menu.edit.toggleComment.text");
        assertEquals("; .text\ntrap 0\n", FxToolkit.call(() -> editor(window).getViewModel().getSource()));
    }

    @Test
    @DisplayName("go to line shows the entered position")
    void goToLine() throws Exception {
        final var window = open("main.s", ".text\ntrap 0\n");
        final var seen = new ArrayList<Object>();
        FxToolkit.run(() -> {
            Platform.runLater(() -> {
                final var dialog = (DialogPane) Window.getWindows().getLast().getScene().getRoot();
                final var field = (TextField) dialog.lookup(".text-field");
                final var button = (Button) dialog.lookupButton(ButtonType.OK);
                seen.add(field.getText());
                field.setText("x");
                seen.add(Boolean.valueOf(button.isDisabled()));
                field.setText("2:4");
                button.fire();
            });
            window.menuItem("main.menu.edit.goToLine.text").fire();
            assertEquals(new TextPosition(1, 3), editor(window).getEditPosition());
        });
        assertEquals(List.of("1", Boolean.TRUE), seen);
    }

    @Test
    @DisplayName("the menu opens the find bar of the active editor and is disabled without one")
    void find() throws Exception {
        final var window = open("main.s", ".text\n");
        window.fire("main.menu.edit.replace.text");
        assertTrue(FxToolkit.call(() -> Boolean.valueOf(
                editor(window).getRoot().lookup("#replaceRow").isVisible())).booleanValue());
        window.fire("main.menu.edit.find.text");
        assertFalse(FxToolkit.call(() -> Boolean.valueOf(
                editor(window).getRoot().lookup("#replaceRow").isVisible())).booleanValue());

        FxToolkit.run(() -> {
            final var tab = window.tabs().filter(t -> t.getUserData() instanceof EditorView).findFirst().orElseThrow();
            tab.getTabPane().getTabs().remove(tab);
        });
        assertFalse(window.isEnabled("main.menu.edit.find.text"));
        assertFalse(window.isEnabled("main.menu.edit.findNext.text"));
    }

    @Test
    @DisplayName("a missing label is found after every edit without compiling")
    void checkedAfterTyping() throws Exception {
        final var window = open("main.s", ".text\nj end\n");
        MainWindow.waitUntil(() -> Boolean.valueOf(problems(window) == 1));

        // The parsed program stays the same, because the comment is behind it
        FxToolkit.run(() -> {
            editor(window).getViewModel().sourceProperty().set(".text\nj end\n; comment\n");
            assertEquals(0, problems(window));
        });
        MainWindow.waitUntil(() -> Boolean.valueOf(problems(window) == 1));

        FxToolkit.run(() -> editor(window).getViewModel().sourceProperty().set(".text\nend: j end\n"));
        Thread.sleep(700);
        FxToolkit.run(() -> assertEquals(0, problems(window)));
    }

    @Test
    @DisplayName("typing leaves no messages in the log at the default level")
    void quietTyping() throws Exception {
        final var window = open("main.s", ".text\n.include\nadd r1 r2\n\"\n");

        try (var lexer = new LogCapture(Lexer.class);
                var linker = new LogCapture(Linker.class);
                var parser = new LogCapture(Parser.class)) {
            edit(window);

            for (final var capture : List.of(lexer, linker, parser)) {
                assertFalse(capture.messages().isEmpty());
                assertEquals(List.of(),
                        capture.messages().stream().filter(message -> !message.startsWith("FINE ")).toList());
            }
        }
    }

    private static void assertFontSize(final int size, final MainWindow window) throws Exception {
        FxToolkit.run(() -> { });
        FxToolkit.run(() -> {
            final var editors = window.controller().getEditorTabs().getEditors();
            assertEquals(2, editors.size());
            window.scene().getRoot().applyCss();
            editors.forEach(editor -> assertEquals(size,
                    ((CodeArea) editor.getRoot().lookup("#sourceCodeArea")).getFont().getSize()));
        });
    }

    private static void scroll(final MainWindow window, final double distance, final boolean control) {
        final var root = editor(window).getRoot();
        Event.fireEvent(root, new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0, false, control, false, false, true,
                false, 0, distance, 0, distance, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, new PickResult(root, 0, 0)));
    }

    /// Without a keyboard, the test platform cannot find the key of a character.
    private static void replaceCharacterKey(final MainWindow window) throws Exception {
        FxToolkit.run(() -> window.menuItem("main.menu.edit.toggleComment.text")
                .setAccelerator(new KeyCodeCombination(KeyCode.F12)));
    }

    private static void press(final Node target, final KeyCode code, final boolean control, final boolean alt) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, control, alt, false));
    }
}
