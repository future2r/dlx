package name.ulbricht.dlx.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@SuppressWarnings("static-method")
@DisplayName("Text position")
final class TextPositionTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            1            | 0         | 0
            ' 12 '       | 11        | 0
            12:5         | 11        | 4
            '3 , 7'      | 2         | 6
            999999999    | 999999998 | 0
            """)
    @DisplayName("reads what the user sees")
    void parse(final String text, final int line, final int column) {
        assertEquals(Optional.of(new TextPosition(line, column)), TextPosition.parse(text));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "0", "-1", "a", "1:", "1:0", ":4", "1:2:3", "99999999999" })
    @DisplayName("rejects other texts")
    void parseInvalid(final String text) {
        assertEquals(Optional.empty(), TextPosition.parse(text));
    }
}
