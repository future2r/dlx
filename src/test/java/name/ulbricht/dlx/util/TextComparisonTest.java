package name.ulbricht.dlx.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import name.ulbricht.dlx.util.TextComparison.Kind;
import name.ulbricht.dlx.util.TextComparison.Line;
import name.ulbricht.dlx.util.TextComparison.Row;

@SuppressWarnings("static-method")
@DisplayName("Text comparison")
final class TextComparisonTest {

    @ParameterizedTest
    @CsvSource({ "abc, abc, a=a b=b c=c", "abc, axc, a=a b≠x c=c", "abc, ac, a=a b- c=c", "ac, abc, a=a b+ c=c",
        "abcd, bxd, a- b=b c≠x d=d", "ab, cde, a≠c b≠d e+", "aab, ab, a=a a- b=b",
        "abcab, cab, a- b- c=c a=a b=b" })
    @DisplayName("puts the lines that belong together side by side")
    void compare(final String oldText, final String newText, final String expected) {
        assertEquals(expected, TextComparison.compare(toLines(oldText), toLines(newText)).stream()
                .map(TextComparisonTest::toString).collect(Collectors.joining(" ")));
    }

    private static String toLines(final String letters) {
        return String.join("\n", letters.split(""));
    }

    private static String toString(final Row row) {
        return switch (row.kind()) {
            case EQUAL -> row.oldLine().text() + "=" + row.newLine().text();
            case CHANGED -> row.oldLine().text() + "≠" + row.newLine().text();
            case REMOVED -> row.oldLine().text() + "-";
            case ADDED -> row.newLine().text() + "+";
        };
    }

    @Test
    @DisplayName("numbers the lines and ignores the kind of the line ends")
    void numbers() {
        final var rows = TextComparison.compare("a\r\nb\r\n", "b\n");
        assertEquals(new Row(Kind.REMOVED, new Line(1, "a"), null), rows.get(0));
        assertEquals(new Row(Kind.EQUAL, new Line(2, "b"), new Line(1, "b")), rows.get(1));
        assertEquals(new Row(Kind.EQUAL, new Line(3, ""), new Line(2, "")), rows.get(2));
    }

    @Test
    @DisplayName("takes a very large difference as one block")
    void large() {
        final var rows = TextComparison.compare(numbered("a"), numbered("b"));
        assertEquals(3000, rows.size());
        assertEquals(Kind.CHANGED, rows.getFirst().kind());
    }

    private static String numbered(final String prefix) {
        return IntStream.range(0, 3000).mapToObj(i -> prefix + i).collect(Collectors.joining("\n"));
    }
}
