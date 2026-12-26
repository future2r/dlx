package name.ulbricht.dlx.util;

import static java.util.Objects.requireNonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/// Compares two texts line by line and puts the lines that belong together side by side.
public final class TextComparison {

    private static final Pattern LINE_END = Pattern.compile("\r\n|\n|\r");

    // Limits the memory: a larger part counts as one block of different lines
    private static final long MAX_CELLS = 4_000_000;

    /// How a line of the old text and a line of the new text belong together.
    public enum Kind {
        /// The line is the same in both texts.
        EQUAL,
        /// The line has another content.
        CHANGED,
        /// The line is only in the old text.
        REMOVED,
        /// The line is only in the new text.
        ADDED
    }

    /// A line of one of the texts.
    ///
    /// @param number the number of the line, beginning with 1
    /// @param text   the content without the line end
    public record Line(int number, String text) {

        /// Validates the record components.
        public Line {
            requireNonNull(text);
        }
    }

    /// Two lines side by side.
    ///
    /// @param kind    how the lines belong together
    /// @param oldLine the line of the old text, or `null` for an added line
    /// @param newLine the line of the new text, or `null` for a removed line
    public record Row(Kind kind, Line oldLine, Line newLine) {

        /// Validates the record components.
        public Row {
            requireNonNull(kind);
        }
    }

    /// Compares two texts. The kind of the line ends makes no difference.
    ///
    /// @param oldText the old text
    /// @param newText the new text
    /// @return all lines of both texts in their order
    public static List<Row> compare(final String oldText, final String newText) {
        return new TextComparison(LINE_END.split(oldText, -1), LINE_END.split(newText, -1)).compare();
    }

    private final String[] oldLines;
    private final String[] newLines;
    private final List<Row> rows = new ArrayList<>();
    // The next lines to be added to the rows
    private int oldIndex;
    private int newIndex;

    private TextComparison(final String[] oldLines, final String[] newLines) {
        this.oldLines = oldLines;
        this.newLines = newLines;
    }

    private List<Row> compare() {
        var start = 0;
        var oldEnd = this.oldLines.length;
        var newEnd = this.newLines.length;
        while (start < Math.min(oldEnd, newEnd) && this.oldLines[start].equals(this.newLines[start])) {
            start++;
        }
        while (Math.min(oldEnd, newEnd) > start && this.oldLines[oldEnd - 1].equals(this.newLines[newEnd - 1])) {
            oldEnd--;
            newEnd--;
        }

        addEqual(start);
        if ((oldEnd - start + 1L) * (newEnd - start + 1L) <= MAX_CELLS) {
            compareMiddle(oldEnd, newEnd);
        }
        addDifferent(oldEnd, newEnd);
        addEqual(this.oldLines.length - oldEnd);
        return List.copyOf(this.rows);
    }

    /// Finds the longest common subsequence of the lines from the current ones to the given ends.
    private void compareMiddle(final int oldEnd, final int newEnd) {
        final var oldStart = this.oldIndex;
        final var newStart = this.newIndex;
        // The number of common lines from a pair of lines to the ends
        final var lengths = new int[oldEnd - oldStart + 1][newEnd - newStart + 1];
        for (var i = oldEnd - 1; i >= oldStart; i--) {
            for (var j = newEnd - 1; j >= newStart; j--) {
                final var row = i - oldStart;
                final var column = j - newStart;
                lengths[row][column] = this.oldLines[i].equals(this.newLines[j]) ? lengths[row + 1][column + 1] + 1
                        : Math.max(lengths[row + 1][column], lengths[row][column + 1]);
            }
        }

        var i = oldStart;
        var j = newStart;
        while (i < oldEnd && j < newEnd) {
            if (this.oldLines[i].equals(this.newLines[j])) {
                addDifferent(i, j);
                addEqual(1);
                i++;
                j++;
            } else if (lengths[i - oldStart + 1][j - newStart] >= lengths[i - oldStart][j - newStart + 1]) {
                i++;
            } else {
                j++;
            }
        }
    }

    private void addEqual(final int count) {
        for (var i = 0; i < count; i++) {
            this.rows.add(new Row(Kind.EQUAL, nextOldLine(), nextNewLine()));
        }
    }

    private void addDifferent(final int oldEnd, final int newEnd) {
        while (this.oldIndex < oldEnd && this.newIndex < newEnd) {
            this.rows.add(new Row(Kind.CHANGED, nextOldLine(), nextNewLine()));
        }
        while (this.oldIndex < oldEnd) {
            this.rows.add(new Row(Kind.REMOVED, nextOldLine(), null));
        }
        while (this.newIndex < newEnd) {
            this.rows.add(new Row(Kind.ADDED, null, nextNewLine()));
        }
    }

    private Line nextOldLine() {
        final var line = this.oldLines[this.oldIndex];
        this.oldIndex++;
        return new Line(this.oldIndex, line);
    }

    private Line nextNewLine() {
        final var line = this.newLines[this.newIndex];
        this.newIndex++;
        return new Line(this.newIndex, line);
    }
}
