package name.ulbricht.dlx.util;

import static java.util.Objects.requireNonNull;

import java.util.ArrayList;
import java.util.List;

/// Finds a text in the lines of a source.
///
/// @param text      the text to find; an empty one is never found
/// @param matchCase whether upper and lower case differ
/// @param wholeWord whether a match must not be a part of a longer word
public record TextSearch(String text, boolean matchCase, boolean wholeWord) {

    /// Validates the record components.
    public TextSearch {
        requireNonNull(text);
    }

    /// Finds all matches, which never overlap.
    ///
    /// @param source the source to search
    /// @return the matches in the order of the source
    public List<TextPosition> matches(final String source) {
        requireNonNull(source);

        final var found = new ArrayList<TextPosition>();
        if (!this.text.isEmpty()) {
            final var lines = source.lines().toList();
            for (var i = 0; i < lines.size(); i++) {
                findInLine(lines.get(i), i, found);
            }
        }
        return List.copyOf(found);
    }

    private void findInLine(final String line, final int index, final List<TextPosition> found) {
        final var length = this.text.length();
        var column = 0;
        while (column <= line.length() - length) {
            if (line.regionMatches(!this.matchCase, column, this.text, 0, length)
                    && (!this.wholeWord || isWholeWord(line, column, column + length))) {
                found.add(new TextPosition(index, column, length));
                column += length;
            } else {
                column++;
            }
        }
    }

    private static boolean isWholeWord(final String line, final int start, final int end) {
        return !(start > 0 && isWordPart(line.charAt(start - 1)) && isWordPart(line.charAt(start)))
                && !(end < line.length() && isWordPart(line.charAt(end - 1)) && isWordPart(line.charAt(end)));
    }

    private static boolean isWordPart(final char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
