package name.ulbricht.dlx.ui.view.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import jfx.incubator.scene.control.richtext.CodeArea;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.dlx.asm.linker.BufferProvider;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.util.TextPosition;

@SuppressWarnings("static-method")
@DisplayName("Editor view")
final class EditorViewTest {

    @Test
    @DisplayName("loading a file cannot be undone, edits can")
    void undo(@TempDir final Path dir) throws Exception {
        final var view = load(dir, "trap 0\n");
        FxToolkit.run(() -> {
            // The undo command belongs to the skin, which CSS creates
            new Scene(view.getRoot()).getRoot().applyCss();
            assertFalse(view.undoableProperty().get());
            assertFalse(view.redoableProperty().get());
            assertFalse(view.getViewModel().isDirty());

            codeArea(view).appendText("; end");
            assertTrue(view.undoableProperty().get());
            assertTrue(view.getViewModel().isDirty());
            assertEquals("trap 0\n; end", view.getViewModel().getSource());

            view.undo();
            assertEquals("trap 0\n", view.getViewModel().getSource());
            assertFalse(view.getViewModel().isDirty());

            view.redo();
            assertTrue(view.getViewModel().isDirty());
        });
    }

    @ParameterizedTest
    @ValueSource(strings = { "\n", "\r\n" })
    @DisplayName("editing keeps the line ends of the file")
    void lineEnds(final String lineEnd, @TempDir final Path dir) throws Exception {
        final var view = load(dir, "trap 1" + lineEnd + "trap 0" + lineEnd);
        FxToolkit.run(() -> {
            codeArea(view).appendText("; end");
            assertEquals("trap 1" + lineEnd + "trap 0" + lineEnd + "; end", view.getViewModel().getSource());
        });
    }

    @ParameterizedTest
    @CsvSource({ "0, 0, 0, 0", "1, 0, 1, 0", "2, 5, 2, 5", "2, 99, 2, 6", "99, 3, 3, 0" })
    @DisplayName("a position is shown in its line and column, at most at the end of the text")
    void showEditPosition(final int line, final int column, final int shownLine, final int shownColumn,
            @TempDir final Path dir) throws Exception {
        final var view = load(dir, "main:\n\ntrap 0\n");
        FxToolkit.run(() -> {
            view.showEditPosition(new TextPosition(line, column));
            assertEquals(new TextPosition(shownLine, shownColumn), view.getEditPosition());
        });
    }

    @Test
    @DisplayName("a file that is loaded again keeps the caret in its line and cannot be undone")
    void reload(@TempDir final Path dir) throws Exception {
        final var view = load(dir, "trap 1\ntrap 0\n");
        FxToolkit.run(() -> {
            new Scene(view.getRoot()).getRoot().applyCss();
            codeArea(view).appendText("; end");
            view.showEditPosition(new TextPosition(1, 3));
        });
        Files.writeString(dir.resolve("program.s"), "trap 2\ntrap 0\ntrap 0\n");

        FxToolkit.run(() -> {
            final var bar = view.getRoot().lookup("#changedBar");
            assertFalse(bar.isVisible());
            view.getViewModel().checkFile(Runnable::run, Runnable::run);
            assertTrue(bar.isVisible());

            ((Button) bar.lookup(".button")).fire();

            assertFalse(bar.isVisible());
            assertEquals("trap 2\ntrap 0\ntrap 0\n", codeArea(view).getText());
            assertEquals(new TextPosition(1, 3), view.getEditPosition());
            assertFalse(view.undoableProperty().get());
            assertFalse(view.getViewModel().isDirty());
        });
    }

    private static EditorView load(final Path dir, final String source) throws Exception {
        final var file = Files.writeString(dir.resolve("program.s"), source);
        return FxToolkit.call(() -> EditorView.load(file, BufferProvider.NONE));
    }

    private static CodeArea codeArea(final EditorView view) {
        return (CodeArea) view.getRoot().getChildrenUnmodifiable().getFirst();
    }
}
