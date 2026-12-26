package name.ulbricht.dlx.asm.format;

import static java.util.Objects.requireNonNull;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/// A change of whole lines of a source.
///
/// @param first the index of the first line that is replaced
/// @param last  the index of the last line that is replaced
/// @param lines the lines that replace them, at least one
/// @param shift how many lines the selection moves down; a negative number moves it up
public record LineEdit(int first, int last, List<String> lines, int shift) {

    private static final String COMMENT_START = ";";

    /// Validates the record components.
    public LineEdit {
        requireNonNull(lines);
        if (first < 0 || last < first) {
            throw new IllegalArgumentException("invalid lines: " + first + " to " + last);
        }
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("lines must not be empty");
        }
        lines = List.copyOf(lines);
    }

    /// Duplicates lines. The selection moves to the copy below them.
    ///
    /// @param source the lines of the source
    /// @param first  the index of the first selected line
    /// @param last   the index of the last selected line
    /// @return the change
    public static LineEdit duplicate(final List<String> source, final int first, final int last) {
        final var block = source.subList(first, last + 1);
        return new LineEdit(first, last, concat(block, block), block.size());
    }

    /// Moves lines up by one line. Nothing changes if they are the first ones.
    ///
    /// @param source the lines of the source
    /// @param first  the index of the first selected line
    /// @param last   the index of the last selected line
    /// @return the change
    public static LineEdit moveUp(final List<String> source, final int first, final int last) {
        final var block = source.subList(first, last + 1);
        return first == 0 ? new LineEdit(first, last, block, 0)
                : new LineEdit(first - 1, last, concat(block, List.of(source.get(first - 1))), -1);
    }

    /// Moves lines down by one line. Nothing changes if they are the last ones.
    ///
    /// @param source the lines of the source
    /// @param first  the index of the first selected line
    /// @param last   the index of the last selected line
    /// @return the change
    public static LineEdit moveDown(final List<String> source, final int first, final int last) {
        final var block = source.subList(first, last + 1);
        return last == source.size() - 1 ? new LineEdit(first, last, block, 0)
                : new LineEdit(first, last + 1, concat(List.of(source.get(last + 1)), block), 1);
    }

    /// Deletes lines together with a line separator. An empty line remains of a source without
    /// other lines.
    ///
    /// @param source the lines of the source
    /// @param first  the index of the first selected line
    /// @param last   the index of the last selected line
    /// @return the change
    public static LineEdit delete(final List<String> source, final int first, final int last) {
        if (last < source.size() - 1) {
            return new LineEdit(first, last + 1, List.of(source.get(last + 1)), 0);
        }
        return first == 0 ? new LineEdit(first, last, List.of(""), 0)
                : new LineEdit(first - 1, last, List.of(source.get(first - 1)), 0);
    }

    /// Turns lines into comments, or back if all of them are comments. Blank lines stay as they are.
    ///
    /// @param source the lines of the source
    /// @param first  the index of the first selected line
    /// @param last   the index of the last selected line
    /// @return the change
    public static LineEdit toggleComment(final List<String> source, final int first, final int last) {
        final var block = source.subList(first, last + 1);
        final var filled = block.stream().filter(line -> !line.isBlank()).toList();
        final var uncomment = filled.stream().allMatch(line -> line.startsWith(COMMENT_START, indentation(line)));
        // The comments begin in the same column
        final var column = filled.stream().mapToInt(LineEdit::indentation).min().orElse(0);
        return new LineEdit(first, last, block.stream().map(line -> {
            if (line.isBlank()) {
                return line;
            }
            return uncomment ? uncomment(line)
                    : line.substring(0, column) + COMMENT_START + " " + line.substring(column);
        }).toList(), 0);
    }

    private static String uncomment(final String line) {
        final var start = indentation(line);
        final var end = start + COMMENT_START.length();
        return line.substring(0, start) + line.substring(line.startsWith(" ", end) ? end + 1 : end);
    }

    private static int indentation(final String line) {
        return IntStream.range(0, line.length()).filter(i -> !Character.isWhitespace(line.charAt(i)))
                .findFirst().orElse(line.length());
    }

    private static List<String> concat(final List<String> lines, final List<String> others) {
        return Stream.concat(lines.stream(), others.stream()).toList();
    }
}
