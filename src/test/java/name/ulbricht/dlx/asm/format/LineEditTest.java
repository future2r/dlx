package name.ulbricht.dlx.asm.format;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@SuppressWarnings("static-method")
@DisplayName("Line edit")
final class LineEditTest {

    private static final List<String> SOURCE = List.of("a", "b", "c", "d");

    @Test
    @DisplayName("invalid changes are rejected")
    void invalid() {
        final var lines = List.of("");
        final var none = List.<String>of();
        assertThrows(IllegalArgumentException.class, () -> new LineEdit(-1, 0, lines, 0));
        assertThrows(IllegalArgumentException.class, () -> new LineEdit(1, 0, lines, 0));
        assertThrows(IllegalArgumentException.class, () -> new LineEdit(0, 0, none, 0));
    }

    @Test
    @DisplayName("duplicating puts a copy below the lines and selects it")
    void duplicate() {
        assertEdit(List.of("a", "b", "c", "b", "c", "d"), 2, LineEdit.duplicate(SOURCE, 1, 2));
        assertEdit(List.of("a", "b", "c", "d", "d"), 1, LineEdit.duplicate(SOURCE, 3, 3));
    }

    @Test
    @DisplayName("moving swaps the lines with their neighbour")
    void move() {
        assertEdit(List.of("b", "c", "a", "d"), -1, LineEdit.moveUp(SOURCE, 1, 2));
        assertEdit(List.of("a", "d", "b", "c"), 1, LineEdit.moveDown(SOURCE, 1, 2));
    }

    @Test
    @DisplayName("lines at the edge of the source cannot be moved further")
    void moveAtEdge() {
        assertEdit(SOURCE, 0, LineEdit.moveUp(SOURCE, 0, 1));
        assertEdit(SOURCE, 0, LineEdit.moveDown(SOURCE, 2, 3));
    }

    @Test
    @DisplayName("deleting leaves at least an empty line")
    void delete() {
        assertEdit(List.of("a", "d"), 0, LineEdit.delete(SOURCE, 1, 2));
        assertEdit(List.of("a", "b"), 0, LineEdit.delete(SOURCE, 2, 3));
        assertEdit(List.of(""), 0, LineEdit.delete(SOURCE, 0, 3));
    }

    @Nested
    @DisplayName("Toggling comments")
    final class ToggleComment {

        @Test
        @DisplayName("aligns the comments and takes them back")
        void toggle() {
            final var source = List.of("  add r1, r2, r3", "", "    nop ; wait");
            final var commented = List.of("  ; add r1, r2, r3", "", "  ;   nop ; wait");

            assertEdit(source, commented, LineEdit.toggleComment(source, 0, 2));
            assertEdit(commented, source, LineEdit.toggleComment(commented, 0, 2));
        }

        @Test
        @DisplayName("comments everything if one line is no comment")
        void mixed() {
            final var source = List.of("; one", "nop");
            assertEdit(source, List.of("; ; one", "; nop"), LineEdit.toggleComment(source, 0, 1));
        }

        @Test
        @DisplayName("needs no space behind the start of a comment")
        void withoutSpace() {
            final var source = List.of(";nop", "\t;", ";  nop");
            assertEdit(source, List.of("nop", "\t", " nop"), LineEdit.toggleComment(source, 0, 2));
        }

        @Test
        @DisplayName("ignores blank lines")
        void blank() {
            final var source = List.of("", "  ");
            assertEdit(source, source, LineEdit.toggleComment(source, 0, 1));
        }

        private void assertEdit(final List<String> source, final List<String> expected, final LineEdit edit) {
            assertEquals(expected, apply(source, edit));
            assertEquals(0, edit.shift());
        }
    }

    private static void assertEdit(final List<String> expected, final int shift, final LineEdit edit) {
        assertEquals(expected, apply(SOURCE, edit));
        assertEquals(shift, edit.shift());
    }

    private static List<String> apply(final List<String> source, final LineEdit edit) {
        final var result = new ArrayList<>(source);
        final var replaced = result.subList(edit.first(), edit.last() + 1);
        replaced.clear();
        replaced.addAll(edit.lines());
        return result;
    }
}
