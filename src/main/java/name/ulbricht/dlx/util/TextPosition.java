package name.ulbricht.dlx.util;

import java.util.Optional;
import java.util.regex.Pattern;

/// A position in the source text.
///
/// Both `line` and `col` are *0-based*: `line` is a direct index into a
/// `List<String>` of source lines; `col` is a direct character offset within
/// that line string.
///
/// Use [#displayLine()] and [#displayColumn()] when showing the position to the
/// user (e.g. in error messages) — those return 1-based values.
///
/// @param line   0-based source line index
/// @param column 0-based character offset within the line
/// @param length length of the text span (0 = point position)
public record TextPosition(int line, int column, int length) {

    private static final Pattern DISPLAYED = Pattern.compile("([1-9]\\d{0,8})(?:\\s*[:,]\\s*([1-9]\\d{0,8}))?");

    /// Reads a position the way it is shown to the user: a 1-based line, optionally followed by a
    /// colon or comma and a 1-based column.
    ///
    /// @param text the text the user entered
    /// @return the position, or empty if the text is not valid
    public static Optional<TextPosition> parse(final String text) {
        final var matcher = DISPLAYED.matcher(text.strip());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        final var column = matcher.group(2) == null ? 1 : Integer.parseInt(matcher.group(2));
        return Optional.of(new TextPosition(Integer.parseInt(matcher.group(1)) - 1, column - 1));
    }

    /// Creates a point position, which has the length `0`.
    ///
    /// @param line   0-based source line index
    /// @param column 0-based character offset within the line
    public TextPosition(final int line, final int column) {
        this(line, column, 0);
    }

    /// Validates that line, column and length are non-negative.
    public TextPosition {
        if (line < 0) {
            throw new IllegalArgumentException("line must be >= 0, got: " + line);
        }
        if (column < 0) {
            throw new IllegalArgumentException("column must be >= 0, got: " + column);
        }
        if (length < 0) {
            throw new IllegalArgumentException("length must be >= 0, got: " + length);
        }
    }

    /// {@return 1-based line number for error messages and user-visible output}
    public int displayLine() {
        return this.line + 1;
    }

    /// {@return 1-based column number for error messages and user-visible output}
    public int displayColumn() {
        return this.column + 1;
    }
}
