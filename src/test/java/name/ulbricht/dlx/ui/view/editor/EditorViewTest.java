package name.ulbricht.dlx.ui.view.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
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
import name.ulbricht.dlx.config.EditorFont;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.util.FontUtil;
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

    @ParameterizedTest
    @ValueSource(strings = { "Shortcut+D", "Alt+Up", "Alt+Down" })
    @DisplayName("the code area leaves the keys of the line commands to the menu")
    void lineKeys(final String keys, @TempDir final Path dir) throws Exception {
        final var view = load(dir, "nop\ntrap 0\n");
        FxToolkit.run(() -> {
            new Scene(view.getRoot()).getRoot().applyCss();
            codeArea(view).select(TextPos.ofLeading(1, 2));
            final var combination = KeyCombination.valueOf(keys);
            final var shortcut = keys.startsWith("Shortcut");
            final var code = KeyCode.valueOf(keys.substring(keys.indexOf('+') + 1).toUpperCase(Locale.ROOT));
            final var mac = System.getProperty("os.name").startsWith("Mac");
            final var event = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, shortcut && !mac, !shortcut,
                    shortcut && mac);
            assertTrue(combination.match(event));
            codeArea(view).fireEvent(event);

            assertEquals("nop\ntrap 0\n", view.getViewModel().getSource());
            assertEquals(new TextPosition(1, 2), view.getEditPosition());
        });
    }

    @Test
    @DisplayName("all parts of the text have the font of the editor")
    void setFont(@TempDir final Path dir) throws Exception {
        final var view = load(dir, "start: add r1, r2, r3 ; comment\n.data\n");
        final var fonts = FxToolkit.call(() -> {
            final var scene = new Scene(view.getRoot(), 400, 300);
            final var font = FontUtil.toFont(new EditorFont("Courier New", 20));
            view.setFont(font);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            assertEquals(font, codeArea(view).getFont());

            return view.getRoot().lookupAll("Text").stream().filter(Text.class::isInstance).map(Text.class::cast)
                    .filter(text -> List.of("start:", "add", "r1", "; comment", ".data").contains(text.getText()))
                    .map(text -> text.getFont().getFamily() + text.getFont().getSize()).toList();
        });
        assertEquals(5, fonts.size());
        assertEquals(1, Set.copyOf(fonts).size(), fonts.toString());
    }

    @Test
    @DisplayName("the next and the previous problem are shown in turn, with their messages")
    void showProblems(@TempDir final Path dir) throws Exception {
        final var view = load(dir, ".text\nadd r1, oops, r3\ntrap 0\nnop oops\n");
        FxToolkit.run(() -> { });
        FxToolkit.run(() -> {
            final var positions = view.getViewModel().getDiagnostics().stream()
                    .map(diagnostic -> diagnostic.pos().line()).distinct().toList();
            assertEquals(List.of(1, 3), positions);

            view.showNextProblem();
            final var first = view.getEditPosition();
            assertEquals(1, first.line());
            assertEquals(view.getViewModel().getDiagnostics().getFirst().message(), view.problemProperty().get());
            view.showNextProblem();
            assertEquals(3, view.getEditPosition().line());
            view.showNextProblem();
            assertEquals(first, view.getEditPosition());
            view.showPreviousProblem();
            assertEquals(3, view.getEditPosition().line());
            view.showPreviousProblem();
            assertEquals(first, view.getEditPosition());

            codeArea(view).clear();
        });
        FxToolkit.run(() -> assertEquals("", view.problemProperty().get()));
        FxToolkit.run(() -> {
            view.showNextProblem();
            view.showPreviousProblem();
            assertEquals(new TextPosition(0, 0), view.getEditPosition());
        });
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

    @ParameterizedTest
    @CsvSource(textBlock = """
            1, 1, 1, 1, a.bb.bb.cc., 2, 1, 2, 1
            0, 1, 1, 1, a.bb.a.bb.cc., 2, 1, 3, 1
            1, 1, 0, 1, a.bb.a.bb.cc., 3, 1, 2, 1
            0, 0, 1, 0, a.a.bb.cc., 1, 0, 2, 0
            """)
    @DisplayName("duplicating selects the copy of the lines with selected characters")
    void duplicateLines(final int anchorLine, final int anchorColumn, final int caretLine, final int caretColumn,
            final String expected, final int newAnchorLine, final int newAnchorColumn, final int newCaretLine,
            final int newCaretColumn, @TempDir final Path dir) throws Exception {
        final var view = load(dir, "a\r\nbb\r\ncc\r\n");
        FxToolkit.run(() -> {
            new Scene(view.getRoot()).getRoot().applyCss();
            final var area = codeArea(view);
            area.select(TextPos.ofLeading(anchorLine, anchorColumn), TextPos.ofLeading(caretLine, caretColumn));

            view.duplicateLines();

            assertEquals(expected.replace(".", "\r\n"), view.getViewModel().getSource());
            assertEquals(TextPos.ofLeading(newAnchorLine, newAnchorColumn), area.getAnchorPosition());
            assertEquals(TextPos.ofLeading(newCaretLine, newCaretColumn), area.getCaretPosition());

            view.undo();
            assertEquals("a\r\nbb\r\ncc\r\n", view.getViewModel().getSource());
            assertFalse(view.undoableProperty().get());
        });
    }

    @Test
    @DisplayName("moving and deleting lines keeps the caret at the text")
    void moveAndDeleteLines(@TempDir final Path dir) throws Exception {
        final var view = load(dir, "a\nbbb\ncc");
        FxToolkit.run(() -> {
            view.showEditPosition(new TextPosition(1, 2));
            view.moveLinesUp();
            assertState("bbb\na\ncc", 0, 2, view);
            view.moveLinesUp();
            assertState("bbb\na\ncc", 0, 2, view);
            view.moveLinesDown();
            view.moveLinesDown();
            assertState("a\ncc\nbbb", 2, 2, view);
            view.deleteLines();
            assertState("a\ncc", 1, 2, view);
            view.deleteLines();
            assertState("a", 0, 1, view);
            view.deleteLines();
            assertState("", 0, 0, view);
        });
    }

    @Test
    @DisplayName("lines moved to the end of the source stay selected")
    void moveLinesToEnd(@TempDir final Path dir) throws Exception {
        final var view = load(dir, "a\nb\nc");
        FxToolkit.run(() -> {
            codeArea(view).select(TextPos.ZERO, TextPos.ofLeading(2, 0));
            view.moveLinesDown();
            assertState("c\na\nb", 2, 1, view);
            assertEquals(TextPos.ofLeading(1, 0), codeArea(view).getAnchorPosition());
            view.moveLinesUp();
            assertEquals("a\nb\nc", view.getViewModel().getSource());
        });
    }

    @ParameterizedTest
    @CsvSource({ "0, 0", "4, 4", "5, 7", "8, 10" })
    @DisplayName("toggling a comment keeps the caret at its character")
    void toggleComment(final int column, final int commentedColumn, @TempDir final Path dir) throws Exception {
        final var view = load(dir, "    trap 0");
        FxToolkit.run(() -> {
            view.showEditPosition(new TextPosition(0, column));
            view.toggleComment();
            assertState("    ; trap 0", 0, commentedColumn, view);
            view.toggleComment();
            assertState("    trap 0", 0, column, view);
        });
    }

    private static void assertState(final String source, final int line, final int column, final EditorView view) {
        assertEquals(source, view.getViewModel().getSource());
        assertEquals(new TextPosition(line, column), view.getEditPosition());
    }

    private static EditorView load(final Path dir, final String source) throws Exception {
        final var file = Files.writeString(dir.resolve("program.s"), source);
        return FxToolkit.call(() -> EditorView.load(file, BufferProvider.NONE));
    }

    private static CodeArea codeArea(final EditorView view) {
        return (CodeArea) view.getRoot().getChildrenUnmodifiable().getFirst();
    }
}
