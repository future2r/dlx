package name.ulbricht.dlx.ui.util;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import javafx.scene.text.Font;
import javafx.scene.text.Text;
import name.ulbricht.dlx.config.EditorFont;

/// Utility class for monospaced fonts.
public final class FontUtil {

    /// Finds the families on first use.
    private static final class Families {

        private static final CompletableFuture<List<String>> MONOSPACED = CompletableFuture
                .supplyAsync(() -> Font.getFamilies().stream().filter(FontUtil::isMonospaced).toList());
    }

    private static final List<String> FALLBACKS = List.of("Consolas", "Menlo", "DejaVu Sans Mono", "Courier New");

    /// {@return the font to draw with, which has another monospaced family if that of the editor font is
    /// not installed}
    ///
    /// @param editorFont the font of the editor
    public static Font toFont(final EditorFont editorFont) {
        final var installed = Font.getFamilies();
        return Font.font(Stream.concat(Stream.of(editorFont.family()), FALLBACKS.stream())
                .filter(installed::contains).findFirst().orElse("Monospaced"), editorFont.size());
    }

    /// {@return the installed monospaced families} They are determined in the background, because all
    /// fonts have to be loaded for that.
    public static CompletableFuture<List<String>> monospacedFamilies() {
        return Families.MONOSPACED.copy();
    }

    private static boolean isMonospaced(final String family) {
        final var font = Font.font(family);
        // A family that cannot be loaded is replaced by the default one
        return font.getFamily().equals(family) && width("iiii", font) == width("WWWW", font);
    }

    private static double width(final String text, final Font font) {
        final var node = new Text(text);
        node.setFont(font);
        return node.getLayoutBounds().getWidth();
    }

    private FontUtil() {
        // Private constructor to prevent instantiation.
    }
}
