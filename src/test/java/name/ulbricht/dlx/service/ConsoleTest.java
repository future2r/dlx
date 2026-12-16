package name.ulbricht.dlx.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings("static-method")
@DisplayName("Console")
final class ConsoleTest {

    @Test
    @DisplayName("removes the oldest output only when the maximum length is exceeded")
    void maximumLength() {
        final var console = new Console();
        console.append("old" + "x".repeat(Console.MAX_LENGTH - 3));
        assertEquals(Console.MAX_LENGTH, console.snapshot().length());

        console.append("new");

        final var text = console.snapshot();
        assertTrue(text.length() <= Console.MAX_LENGTH);
        assertTrue(text.startsWith("x"));
        assertTrue(text.endsWith("xnew"));
    }
}
