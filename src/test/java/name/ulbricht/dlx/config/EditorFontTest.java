package name.ulbricht.dlx.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings("static-method")
@DisplayName("Editor font")
final class EditorFontTest {

    @Test
    @DisplayName("a new size is limited to the valid ones")
    void withSize() {
        final var font = new EditorFont("Any", 12);
        assertEquals(new EditorFont("Any", 13), font.withSize(13));
        assertEquals(EditorFont.MIN_SIZE, font.withSize(0).size());
        assertEquals(EditorFont.MAX_SIZE, font.withSize(1000).size());
    }

    @Test
    @DisplayName("invalid values are rejected")
    void invalid() {
        assertThrows(IllegalArgumentException.class, () -> new EditorFont(" ", 12));
        assertThrows(IllegalArgumentException.class, () -> new EditorFont("Any", EditorFont.MIN_SIZE - 1));
        assertThrows(IllegalArgumentException.class, () -> new EditorFont("Any", EditorFont.MAX_SIZE + 1));
    }
}
