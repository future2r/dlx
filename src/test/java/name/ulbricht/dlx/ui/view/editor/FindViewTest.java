package name.ulbricht.dlx.ui.view.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import jfx.incubator.scene.control.richtext.CodeArea;
import jfx.incubator.scene.control.richtext.TextPos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.dlx.asm.linker.BufferProvider;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.i18n.Messages;

@DisplayName("Find bar")
final class FindViewTest {

    private static final String SOURCE = "lw r1, 0(r1)\r\nadd r2, r1, r10\r\ntrap 0\r\n";

    @TempDir
    private Path dir;

    private EditorView view;

    @BeforeEach
    void load() throws Exception {
        final var file = Files.writeString(this.dir.resolve("program.s"), SOURCE);
        this.view = FxToolkit.call(() -> {
            final var editor = EditorView.load(file, BufferProvider.NONE);
            // Undo and the keys of the text fields belong to the skins, which CSS creates
            new Scene(editor.getRoot()).getRoot().applyCss();
            editor.getRoot().layout();
            return editor;
        });
    }

    @Test
    @DisplayName("typing shows the first match, Enter and F3 the next ones")
    void find() throws Exception {
        FxToolkit.run(() -> {
            assertFalse(node("#findRoot").isVisible());
            this.view.find();
            assertTrue(node("#findRoot").isVisible());
            assertFalse(node("#replaceRow").isVisible());

            query().setText("r1");
            assertSelection(0, 3, 5);
            assertEquals(Messages.getString("find.position.text").formatted(1, 4), status());

            query().fireEvent(new ActionEvent());
            assertSelection(0, 9, 11);
            this.view.findNext();
            assertSelection(1, 8, 10);
            press(query(), KeyCode.ENTER, true, false);
            assertSelection(0, 9, 11);

            query().setText("nothing");
            assertEquals(Messages.getString("find.none.text"), status());
            assertTrue(node("#nextButton").isDisable());
        });
    }

    @Test
    @DisplayName("the selected text is the text to find, F3 works with the bar closed")
    void findSelection() throws Exception {
        FxToolkit.run(() -> {
            codeArea().select(TextPos.ofLeading(1, 8), TextPos.ofLeading(1, 10));
            this.view.find();
            assertEquals("r1", query().getText());
            assertSelection(1, 8, 10);

            press(query(), KeyCode.ESCAPE, false, false);
            assertFalse(node("#findRoot").isVisible());
            this.view.findNext();
            assertSelection(1, 12, 14);
            assertFalse(node("#findRoot").isVisible());

            // Several lines are not a text to find
            codeArea().select(TextPos.ofLeading(0, 0), TextPos.ofLeading(1, 3));
            this.view.find();
            assertEquals("r1", query().getText());
        });
    }

    @Test
    @DisplayName("searching without a text or a match shows the bar")
    void nothingToFind() throws Exception {
        FxToolkit.run(() -> {
            this.view.findNext();
            assertTrue(node("#findRoot").isVisible());
            query().setText("nothing");
            assertEquals(Messages.getString("find.none.text"), status());
            press(query(), KeyCode.ESCAPE, false, false);

            this.view.findPrevious();
            assertTrue(node("#findRoot").isVisible());
            assertEquals("nothing", query().getText());
        });
    }

    @Test
    @DisplayName("replace changes the selected match and shows the next one")
    void replace() throws Exception {
        FxToolkit.run(() -> {
            this.view.replace();
            assertTrue(node("#replaceRow").isVisible());
            query().setText("r1");
            replacement().setText("r1x");

            button("#replaceButton").fire();
            assertEquals(SOURCE.replaceFirst("r1", "r1x"), source());
            // The new text contains the text to find, but it is not replaced again
            assertSelection(0, 10, 12);

            // Without a selected match there is nothing to replace yet
            codeArea().select(TextPos.ofLeading(1, 0));
            button("#replaceButton").fire();
            assertEquals(SOURCE.replaceFirst("r1", "r1x"), source());
            assertSelection(1, 8, 10);
        });
    }

    @Test
    @DisplayName("replace all keeps the line ends and is undone at once")
    void replaceAll() throws Exception {
        FxToolkit.run(() -> {
            this.view.replace();
            query().setText("r1");
            ((ToggleButton) node("#wholeWordToggleButton")).setSelected(true);
            replacement().setText("r3");

            button("#replaceAllButton").fire();
            assertEquals("lw r3, 0(r3)\r\nadd r2, r3, r10\r\ntrap 0\r\n", source());
            assertEquals(Messages.getString("find.replaced.text").formatted(3), status());
            assertTrue(this.view.getViewModel().isDirty());

            this.view.undo();
            assertEquals(SOURCE, source());
            assertFalse(this.view.undoableProperty().get());
        });
    }

    @Test
    @DisplayName("Ctrl+H in the text to find opens the replacement and deletes nothing")
    void replaceKeys() throws Exception {
        FxToolkit.run(() -> {
            this.view.find();
            query().setText("r1");
            query().end();
            press(query(), KeyCode.H, false, true);
            assertEquals("r1", query().getText());
            assertTrue(node("#replaceRow").isVisible());
        });
    }

    @Test
    @DisplayName("Ctrl+H in the source opens the replacement of the selected text and deletes nothing")
    void replaceKeysInSource() throws Exception {
        FxToolkit.run(() -> {
            codeArea().select(TextPos.ofLeading(0, 3), TextPos.ofLeading(0, 5));
            press(codeArea(), KeyCode.H, false, true);
            assertEquals(SOURCE, source());
            assertTrue(node("#replaceRow").isVisible());
            assertEquals("r1", query().getText());
        });
    }

    @Test
    @DisplayName("a selection with a tab, which a text field cannot contain, is not the text to find")
    void findTab() throws Exception {
        FxToolkit.run(() -> {
            query().setText("r1");
            codeArea().appendText("\tj\tend");
            codeArea().select(TextPos.ofLeading(3, 1), TextPos.ofLeading(3, 6));
            this.view.find();
            assertEquals("r1", query().getText());
        });
    }

    private void assertSelection(final int line, final int start, final int end) {
        final var selection = codeArea().getSelection();
        assertEquals(TextPos.ofLeading(line, start), selection.getMin());
        assertEquals(TextPos.ofLeading(line, end), selection.getMax());
    }

    private static void press(final Node target, final KeyCode code, final boolean shift, final boolean control) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, control, false, false));
    }

    private Node node(final String id) {
        return this.view.getRoot().lookup(id);
    }

    private Button button(final String id) {
        return (Button) node(id);
    }

    private TextField query() {
        return (TextField) node("#queryField");
    }

    private TextField replacement() {
        return (TextField) node("#replacementField");
    }

    private String status() {
        return ((Label) node("#statusLabel")).getText();
    }

    private String source() {
        return this.view.getViewModel().getSource();
    }

    private CodeArea codeArea() {
        return (CodeArea) node("#sourceCodeArea");
    }
}
