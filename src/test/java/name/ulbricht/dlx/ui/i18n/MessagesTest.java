package name.ulbricht.dlx.ui.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.TreeSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@SuppressWarnings("static-method")
@DisplayName("Messages")
final class MessagesTest {

    private static final Path FOLDER = Path.of("src/main/resources/name/ulbricht/dlx/ui/i18n");

    @Test
    @DisplayName("English and German texts have the same keys and no empty values")
    void sameKeys() throws IOException {
        final var english = load("messages.properties");
        final var german = load("messages_de.properties");

        assertEquals(new TreeSet<>(english.stringPropertyNames()), new TreeSet<>(german.stringPropertyNames()));
        assertEquals(List.of(), emptyKeys(english));
        assertEquals(List.of(), emptyKeys(german));
    }

    @ParameterizedTest
    @ValueSource(strings = { "messages.properties", "messages_de.properties" })
    @DisplayName("the mnemonics of a menu are unique")
    void uniqueMnemonics(final String fileName) throws IOException {
        final var messages = load(fileName);
        final var used = new TreeSet<String>();
        for (final var key : new TreeSet<>(messages.stringPropertyNames())) {
            final var mnemonic = messages.getProperty(key).indexOf('_') + 1;
            if (key.startsWith("main.menu.") && mnemonic > 0) {
                // The texts of the menus themselves have a shorter key than those of their items
                final var parts = key.split("\\.");
                final var menu = parts.length == 4 ? "menu bar" : parts[2];
                final var letter = messages.getProperty(key).substring(mnemonic, mnemonic + 1).toUpperCase(Locale.ROOT);
                assertTrue(used.add(menu + " " + letter), () -> key + " uses " + letter + " again");
            }
        }
        assertFalse(used.isEmpty());
    }

    private static List<String> emptyKeys(final Properties properties) {
        return properties.stringPropertyNames().stream()
                .filter(key -> properties.getProperty(key).isBlank())
                .sorted()
                .toList();
    }

    private static Properties load(final String fileName) throws IOException {
        final var properties = new Properties();
        try (var reader = Files.newBufferedReader(FOLDER.resolve(fileName))) {
            properties.load(reader);
        }
        return properties;
    }
}
