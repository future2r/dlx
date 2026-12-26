package name.ulbricht.dlx.ui.view.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import name.ulbricht.dlx.util.TextPosition;

@SuppressWarnings("static-method")
@DisplayName("Find and replace")
final class FindViewModelTest {

    @ParameterizedTest
    @CsvSource({
        "r1, false, false, 4", "R1, true, false, 1", "r1, false, true, 3", "R1, true, true, 1",
        "'(r1', false, true, 1", "r2, false, false, 0", "'', false, false, 0", "'r1\n', false, false, 0" })
    @DisplayName("the options limit the matches")
    void options(final String query, final boolean matchCase, final boolean wholeWord, final int count) {
        final var model = model("lw r1, 0(r1)\r\nadd R1, r10\r\n", query);
        model.matchCaseProperty().set(matchCase);
        model.wholeWordProperty().set(wholeWord);

        assertEquals(count, model.getMatches().size());
    }

    @Test
    @DisplayName("matches do not overlap and follow the source")
    void matches() {
        final var model = model("aaaa\n\nbaa", "aa");
        assertEquals(List.of(new TextPosition(0, 0, 2), new TextPosition(0, 2, 2), new TextPosition(2, 1, 2)),
                model.getMatches());

        model.sourceProperty().set("aa");
        assertEquals(List.of(new TextPosition(0, 0, 2)), model.getMatches());
    }

    @Test
    @DisplayName("the search goes on at the other end")
    void wrap() {
        final var model = model("a\nb a", "a");
        final var first = new TextPosition(0, 0, 1);
        final var second = new TextPosition(1, 2, 1);

        assertEquals(first, model.next(new TextPosition(0, 0)).orElseThrow());
        assertEquals(second, model.next(new TextPosition(0, 1)).orElseThrow());
        assertEquals(first, model.next(new TextPosition(1, 3)).orElseThrow());
        assertEquals(first, model.previous(new TextPosition(1, 2)).orElseThrow());
        assertEquals(second, model.previous(new TextPosition(0, 0)).orElseThrow());
        assertTrue(model("b", "a").next(new TextPosition(0, 0)).isEmpty());
    }

    @Test
    @DisplayName("all matches are replaced, the text between them stays")
    void replaceMatches() {
        final var model = model("x a, a\r\n\r\ny\r\na z", "a");
        model.replacementProperty().set("$1a");
        assertEquals("$1a, $1a\n\ny\n$1a", model.replaceMatches());
    }

    private static FindViewModel model(final String source, final String query) {
        final var model = new FindViewModel();
        model.sourceProperty().set(source);
        model.queryProperty().set(query);
        return model;
    }

    @Test
    @DisplayName("an editor without a source has no matches")
    void noSource() {
        final var viewModel = new FindViewModel();
        viewModel.sourceProperty().set("add");
        viewModel.queryProperty().set("add");
        assertEquals(1, viewModel.getMatches().size());

        viewModel.sourceProperty().set(null);
        assertEquals(List.of(), viewModel.getMatches());
    }
}
