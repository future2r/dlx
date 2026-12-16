package name.ulbricht.dlx.ui.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@SuppressWarnings("static-method")
@DisplayName("Formatting of values")
final class FormatUtilTest {

    @ParameterizedTest
    @CsvSource({
        "0, 00 00 00 00, 00000000 00000000 00000000 00000000",
        "-2, FF FF FF FE, 11111111 11111111 11111111 11111110",
        "16909060, 01 02 03 04, 00000001 00000010 00000011 00000100"
    })
    @DisplayName("words have four bytes with leading zeros")
    void words(final int value, final String hexadecimal, final String binary) {
        assertEquals(hexadecimal, FormatUtil.hexadecimal(value));
        assertEquals(binary, FormatUtil.binaryWord(value));
    }

    @ParameterizedTest
    @CsvSource({ "512, 512 Bytes", "1024, 1 KB", "1500, 1500 Bytes", "4096, 4 KB" })
    @DisplayName("only whole kilobytes are shown as KB")
    void bytes(final int bytes, final String expected) {
        assertEquals(expected, FormatUtil.formatBytes(bytes));
    }
}
