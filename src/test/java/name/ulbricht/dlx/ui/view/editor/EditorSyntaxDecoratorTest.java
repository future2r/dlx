package name.ulbricht.dlx.ui.view.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import name.ulbricht.dlx.asm.Diagnostic;
import name.ulbricht.dlx.asm.lexer.Lexer;
import name.ulbricht.dlx.asm.lexer.LexerMode;
import name.ulbricht.dlx.util.TextPosition;

@SuppressWarnings("static-method")
@DisplayName("Editor syntax decorator")
final class EditorSyntaxDecoratorTest {

    private static final UUID SOURCE_ID = UUID.randomUUID();

    @ParameterizedTest
    @CsvSource({ "4, 2, 4, 2", "4, 0, 4, 2", "0, 0, 0, 3", "4, 99, 4, 8", "12, 0, 9, 1", "99, 3, 9, 1" })
    @DisplayName("a problem underlines its token, or the last character if something is missing")
    void marks(final int column, final int length, final int start, final int markLength) {
        assertEquals(List.of(new EditorSyntaxDecorator.Mark(start, markLength, "code-error")),
                marks("add r1, r2  ", problem(Diagnostic.Severity.ERROR, 3, column, length)));
    }

    @Test
    @DisplayName("warnings look different, an empty line and other lines have no marks")
    void otherMarks() {
        assertEquals(List.of(new EditorSyntaxDecorator.Mark(0, 2, "code-warning")),
                marks("r1:", problem(Diagnostic.Severity.WARNING, 3, 0, 2)));
        assertEquals(List.of(), marks("", problem(Diagnostic.Severity.ERROR, 3, 0, 0)));
        assertEquals(List.of(), marks("add", problem(Diagnostic.Severity.ERROR, 2, 0, 3)));
    }

    @Test
    @DisplayName("the lines of the old and the new problems are drawn again, but only after a change")
    void changedLines() {
        final var decorator = new EditorSyntaxDecorator();
        final var first = problem(Diagnostic.Severity.ERROR, 2, 0, 3);
        assertTrue(decorator.setDiagnostics(List.of()).isEmpty());

        decorator.setDiagnostics(List.of(first));
        assertTrue(decorator.setDiagnostics(List.of(first)).isEmpty());

        final var lines = decorator.setDiagnostics(List.of(problem(Diagnostic.Severity.ERROR, 5, 0, 3))).orElseThrow();
        assertEquals(2, lines.getMin());
        assertEquals(5, lines.getMax());
    }

    @Test
    @DisplayName("problems are found by their underlined characters")
    void problems() {
        final var decorator = new EditorSyntaxDecorator();
        final var first = problem(Diagnostic.Severity.ERROR, 0, 4, 2);
        final var empty = problem(Diagnostic.Severity.ERROR, 1, 0, 0);
        decorator.setDiagnostics(List.of(first, empty, problem(Diagnostic.Severity.ERROR, 7, 0, 1)));

        assertEquals(List.of(), decorator.problems(0, "add r1", 3, 4));
        assertEquals(List.of(first), decorator.problems(0, "add r1", 4, 5));
        assertEquals(List.of(first), decorator.problems(0, "add r1", 5, 7));
        assertEquals(List.of(), decorator.problems(0, "add r1", 6, 7));
        assertEquals(List.of(empty), decorator.problems(1, "", -1, 1));

        assertEquals(List.of(new TextPosition(0, 4), new TextPosition(1, 0)),
                List.copyOf(decorator.problemPositions(2, index -> index == 0 ? "add r1" : "")));
    }

    private static Diagnostic problem(final Diagnostic.Severity severity, final int line, final int column,
            final int length) {
        return new Diagnostic(Diagnostic.Stage.PARSING, severity, SOURCE_ID, new TextPosition(line, column, length),
                "Problem");
    }

    private static List<EditorSyntaxDecorator.Mark> marks(final String line, final Diagnostic diagnostic) {
        final var decorator = new EditorSyntaxDecorator();
        decorator.setDiagnostics(List.of(diagnostic));
        return decorator.marks(3, line, new Lexer(LexerMode.HIGHLIGHTING).tokenizeLine(line, 3));
    }
}
