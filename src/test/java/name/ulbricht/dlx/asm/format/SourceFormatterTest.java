package name.ulbricht.dlx.asm.format;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.dlx.asm.lexer.Lexer;
import name.ulbricht.dlx.asm.lexer.LexerMode;
import name.ulbricht.dlx.asm.lexer.Token;
import name.ulbricht.dlx.ui.view.editor.EditorView;

@DisplayName("Source formatter")
final class SourceFormatterTest {

    private final SourceFormatter formatter = new SourceFormatter();

    @ParameterizedTest
    @CsvSource(ignoreLeadingAndTrailingWhitespace = false, delimiter = '|', textBlock = """
            add r1,r2 ,r3|        add     r1, r2, r3
            loop:lw r1 , a ( r2 )|loop:   lw      r1, a(r2)
              sw (r2),r1|        sw      (r2), r1
            sw r1,(r2)|        sw      r1, (r2)
            nop|        nop
            JAL Sub|        JAL     Sub
              end:  |end:
            averylonglabel:add r1,r2,r3|averylonglabel: add r1, r2, r3
            x: .word  1,-2,0xFF|x:      .word 1, -2, 0xFF
              .text  |        .text
            s:.asciiz  "a ,  b ; c"  |s:      .asciiz "a ,  b ; c"
            adi r1,r2,3|        adi     r1, r2, 3
            """)
    @DisplayName("labels, statements and operands stand in columns")
    void columns(final String line, final String expected) {
        assertFormatted(List.of(line), List.of(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = { "  add r1,  r2, #3  ", " .unknown  1", "lw  r1 , 99999999999", "end :  " })
    @DisplayName("a line with something unknown stays as it is")
    void unknown(final String line) {
        assertFormatted(List.of(line), List.of(line));
    }

    @Test
    @DisplayName("comments keep the start of the line, follow the code or continue the one above")
    void comments() {
        assertFormatted(List.of(
                "; head  ",
                "  ; section",
                "trap 0 ; end",
                "       ; goes on",
                "   ; new",
                "       ; also new",
                "s: .asciiz \"a string that is too long\";text",
                "",
                " \t "),
                List.of(
                "; head",
                "        ; section",
                "        trap    0                 ; end",
                "                                  ; goes on",
                "        ; new",
                "        ; also new",
                "s:      .asciiz \"a string that is too long\" ;text",
                "",
                ""));
    }

    @ParameterizedTest
    @ValueSource(strings = { "hello.s", "include_main.s", "include_utils.s", "infinite.s", "memcopy.s", "uppercase.s" })
    @DisplayName("the example programs are formatted")
    void examples(final String name) throws IOException {
        final var lines = Files.readAllLines(Path.of("assets/examples", name));
        assertFormatted(lines, lines);
    }

    @Test
    @DisplayName("a new program is formatted")
    void newProgram() throws IOException {
        try (var in = EditorView.class.getResourceAsStream("example.s")) {
            final var lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
            assertFormatted(lines, lines);
        }
    }

    /// Also checks that the tokens stay the same and that formatting again changes nothing.
    private void assertFormatted(final List<String> lines, final List<String> expected) {
        final var formatted = this.formatter.format(lines);
        assertEquals(expected, formatted);
        assertEquals(tokens(lines), tokens(formatted));
        assertEquals(formatted, this.formatter.format(formatted));
    }

    private static List<List<String>> tokens(final List<String> lines) {
        final var lexer = new Lexer(LexerMode.ASSEMBLER);
        return lines.stream().map(line -> lexer.tokenizeLine(line, 0).stream().map(Token::raw).toList()).toList();
    }
}
