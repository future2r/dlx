package name.ulbricht.dlx.ui.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.TimeUnit;

import javafx.scene.text.Font;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.config.EditorFont;
import name.ulbricht.dlx.ui.FxToolkit;

@SuppressWarnings("static-method")
@DisplayName("Font utilities")
final class FontUtilTest {

    @Test
    @DisplayName("a family that is not installed is replaced by a monospaced one")
    void toFont() throws Exception {
        FxToolkit.run(() -> {
            final var family = Font.getFamilies().getFirst();
            assertEquals(Font.font(family, 20), FontUtil.toFont(new EditorFont(family, 20)));

            final var replacement = FontUtil.toFont(new EditorFont("Not installed", 20));
            assertEquals(20, replacement.getSize());
            assertFalse(replacement.getFamily().equals(Font.getDefault().getFamily()));
        });
    }

    @Test
    @DisplayName("only some of the installed families are monospaced")
    void monospacedFamilies() throws Exception {
        final var families = FontUtil.monospacedFamilies().get(60, TimeUnit.SECONDS);
        FxToolkit.run(() -> {
            assertTrue(Font.getFamilies().containsAll(families));
            assertFalse(families.contains(Font.getDefault().getFamily()));
            assertTrue(families.contains(FontUtil.toFont(EditorFont.DEFAULT).getFamily()));
        });
    }
}
