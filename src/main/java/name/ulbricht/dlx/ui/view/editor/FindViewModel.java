package name.ulbricht.dlx.ui.view.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import name.ulbricht.dlx.util.TextPosition;

/// Finds a text in the lines of a source and replaces it. The matches always belong to the current
/// source, text and options.
final class FindViewModel {

    private final StringProperty source = new SimpleStringProperty("");
    private final StringProperty query = new SimpleStringProperty("");
    private final StringProperty replacement = new SimpleStringProperty("");
    private final BooleanProperty matchCase = new SimpleBooleanProperty();
    private final BooleanProperty wholeWord = new SimpleBooleanProperty();
    private final ReadOnlyObjectWrapper<List<TextPosition>> matches = new ReadOnlyObjectWrapper<>(List.of());

    FindViewModel() {
        this.source.subscribe(this::updateMatches);
        this.query.subscribe(this::updateMatches);
        this.matchCase.subscribe(this::updateMatches);
        this.wholeWord.subscribe(this::updateMatches);
    }

    /// {@return the text to search}
    StringProperty sourceProperty() {
        return this.source;
    }

    /// {@return the text to find}
    StringProperty queryProperty() {
        return this.query;
    }

    /// {@return the text that replaces a match}
    StringProperty replacementProperty() {
        return this.replacement;
    }

    /// {@return whether upper and lower case differ}
    BooleanProperty matchCaseProperty() {
        return this.matchCase;
    }

    /// {@return whether a match must not be a part of a longer word}
    BooleanProperty wholeWordProperty() {
        return this.wholeWord;
    }

    /// {@return the matches in the order of the source}
    ReadOnlyObjectProperty<List<TextPosition>> matchesProperty() {
        return this.matches.getReadOnlyProperty();
    }

    /// {@return the matches in the order of the source}
    List<TextPosition> getMatches() {
        return this.matches.get();
    }

    /// {@return the first match that does not start before the position, or else the first of the source}
    ///
    /// @param position where to start
    Optional<TextPosition> next(final TextPosition position) {
        return getMatches().stream().filter(match -> !isBefore(match, position)).findFirst()
                .or(() -> getMatches().stream().findFirst());
    }

    /// {@return the last match that starts before the position, or else the last of the source}
    ///
    /// @param position where to start
    Optional<TextPosition> previous(final TextPosition position) {
        final var all = getMatches();
        return all.reversed().stream().filter(match -> isBefore(match, position)).findFirst()
                .or(() -> all.reversed().stream().findFirst());
    }

    private static boolean isBefore(final TextPosition match, final TextPosition position) {
        return match.line() < position.line()
                || match.line() == position.line() && match.column() < position.column();
    }

    /// {@return the source from the start of the first match to the end of the last one, with every
    /// match replaced and `\n` between the lines} There must be a match.
    String replaceMatches() {
        final var lines = this.source.get().lines().toList();
        final var result = new StringBuilder();
        var line = getMatches().getFirst().line();
        var column = getMatches().getFirst().column();
        for (final var match : getMatches()) {
            while (line < match.line()) {
                result.append(lines.get(line).substring(column)).append('\n');
                line++;
                column = 0;
            }
            result.append(lines.get(line), column, match.column()).append(this.replacement.get());
            column = match.column() + match.length();
        }
        return result.toString();
    }

    private void updateMatches() {
        final var text = this.query.get();
        final var found = new ArrayList<TextPosition>();
        if (!text.isEmpty()) {
            final var lines = this.source.get().lines().toList();
            for (var i = 0; i < lines.size(); i++) {
                findInLine(lines.get(i), i, text, found);
            }
        }
        this.matches.set(List.copyOf(found));
    }

    private void findInLine(final String line, final int index, final String text, final List<TextPosition> found) {
        final var length = text.length();
        var column = 0;
        while (column <= line.length() - length) {
            if (line.regionMatches(!this.matchCase.get(), column, text, 0, length)
                    && (!this.wholeWord.get() || isWholeWord(line, column, column + length))) {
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
