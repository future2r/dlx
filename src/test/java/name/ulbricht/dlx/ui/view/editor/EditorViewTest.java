package name.ulbricht.dlx.ui.view.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.text.Text;
import jfx.incubator.scene.control.richtext.CodeArea;
import jfx.incubator.scene.control.richtext.TextPos;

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

    @Test
    @DisplayName("problems are underlined in the text, and the mark follows every edit")
    void problems(@TempDir final Path dir) throws Exception {
        final var view = load(dir, ".text\nadd r1, r2, r3\ntrap 0\n");
        FxToolkit.run(() -> new Scene(view.getRoot(), 400, 300));
        assertEquals(List.of(), underlined(view));

        FxToolkit.run(() -> codeArea(view).appendText("add r1, oops, r3\n"));
        assertEquals(List.of("add r1, oops, r3"), underlined(view));

        FxToolkit.run(() -> codeArea(view).replaceText(TextPos.ZERO, TextPos.ZERO, "\n\n"));
        assertEquals(List.of("add r1, oops, r3"), underlined(view));
        assertTrue(view.getViewModel().isDirty());

        // Shorter than the line of the old problem
        FxToolkit.run(() -> {
            codeArea(view).clear();
            codeArea(view).appendText(".text\n");
        });
        assertEquals(List.of(), underlined(view));

        // Only the compiler finds a missing label, long after the line was drawn
        FxToolkit.run(() -> codeArea(view).appendText("j nowhere\n"));
        assertEquals(List.of(), underlined(view));
        FxToolkit.run(() -> assertFalse(view.getViewModel().compile()));
        assertEquals(List.of("j nowhere"), underlined(view));
    }

    /// {@return the text of the lines that are drawn with an underlined error}
    private static List<String> underlined(final EditorView view) throws Exception {
        // The marks are updated after the edit
        FxToolkit.run(() -> { });
        return FxToolkit.call(() -> {
            final var root = view.getRoot();
            root.applyCss();
            root.layout();
            return root.lookupAll(".code-error").stream()
                    .map(mark -> mark.getParent().getChildrenUnmodifiable().stream()
                            .filter(Text.class::isInstance).map(text -> ((Text) text).getText())
                            .collect(Collectors.joining()))
                    .toList();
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

    @Test
    @DisplayName("formatting is a single change that keeps the line ends and the caret at its character")
    void format(@TempDir final Path dir) throws Exception {
        final var source = "; head\r\nl:add r1,r2,r3\r\n   \r\n  trap 0\r\n; end\r\n";
        final var view = load(dir, source);
        FxToolkit.run(() -> {
            new Scene(view.getRoot()).getRoot().applyCss();
            view.showEditPosition(new TextPosition(1, 10));

            view.format();

            final var formatted = "; head\r\nl:      add     r1, r2, r3\r\n\r\n        trap    0\r\n; end\r\n";
            assertEquals(formatted, view.getViewModel().getSource());
            assertEquals(new TextPosition(1, 21), view.getEditPosition());
            assertTrue(view.getViewModel().isDirty());

            view.undo();
            assertEquals(source, view.getViewModel().getSource());
            assertFalse(view.undoableProperty().get());
        });
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            0, 8, 8
            0, 4, 4
            0, 16, 16
            1, 0, 8
            1, 1, 8
            1, 2, 8
            1, 3, 9
            1, 5, 11
            1, 6, 16
            1, 8, 18
            1, 9, 20
            1, 14, 26
            1, 16, 26
            2, 3, 0
            """)
    @DisplayName("formatting keeps the caret in front of the same character, and in an unchanged line in its column")
    void formatCaret(final int line, final int column, final int newColumn, @TempDir final Path dir) throws Exception {
        final var view = load(dir, "        add     r1, r2, r3\n  add r1,r2,r3  \n   ");
        FxToolkit.run(() -> {
            view.showEditPosition(new TextPosition(line, column));
            view.format();
            assertEquals(new TextPosition(line, newColumn), view.getEditPosition());
        });
    }

    @Test
    @DisplayName("formatting a formatted program changes nothing")
    void formatAgain(@TempDir final Path dir) throws Exception {
        final var view = load(dir, "        trap    0");
        FxToolkit.run(() -> {
            new Scene(view.getRoot()).getRoot().applyCss();
            view.format();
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
