package name.ulbricht.dlx.ui.view.preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.TimeUnit;

import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.TitledPane;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.config.EditorFont;
import name.ulbricht.dlx.config.MemorySize;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.util.FontUtil;
import name.ulbricht.dlx.ui.view.ViewServices;

@SuppressWarnings("static-method")
@DisplayName("Preferences view")
final class PreferencesViewTest {

    @BeforeEach
    void setUp() {
        ViewServices.userPreferences().putMemorySize(MemorySize.LARGE);
    }

    @AfterEach
    void tearDown() {
        ViewServices.userPreferences().putMemorySize(UserPreferences.DEFAULT_MEMORY_SIZE);
    }

    @Test
    @DisplayName("every choice has a text")
    void choices() throws Exception {
        FxToolkit.run(() -> {
            final var boxes = choiceBoxes((Parent) PreferencesView.dialog(null).getDialogPane().getContent());
            assertEquals(6, boxes.size());
            boxes.forEach(PreferencesViewTest::assertTexts);
        });
    }

    @Test
    @DisplayName("restored defaults are stored with OK")
    void restoreDefaults() throws Exception {
        FxToolkit.run(() -> {
            final var pane = PreferencesView.dialog(null).getDialogPane();
            final var restore = pane.getButtonTypes().stream()
                    .filter(type -> type != ButtonType.OK && type != ButtonType.CANCEL).findFirst().orElseThrow();

            ((Button) pane.lookupButton(restore)).fire();
            assertEquals(MemorySize.LARGE, ViewServices.userPreferences().getMemorySize());

            ((Button) pane.lookupButton(ButtonType.OK)).fire();
            assertEquals(UserPreferences.DEFAULT_MEMORY_SIZE, ViewServices.userPreferences().getMemorySize());
        });
    }

    private static List<ChoiceBox<?>> choiceBoxes(final Parent content) {
        // The content of a titled pane becomes its child only when it is shown
        return content.getChildrenUnmodifiable().stream()
                .filter(TitledPane.class::isInstance)
                .flatMap(pane -> ((Parent) ((TitledPane) pane).getContent()).getChildrenUnmodifiable().stream())
                .filter(ChoiceBox.class::isInstance)
                .<ChoiceBox<?>>map(node -> (ChoiceBox<?>) node)
                .toList();
    }

    @Test
    @DisplayName("the font stays selected when the installed ones are added")
    void fonts() throws Exception {
        final var font = new EditorFont("Not installed", 17);
        ViewServices.userPreferences().putEditorFont(font);
        try {
            final var pane = FxToolkit.call(() -> PreferencesView.dialog(null).getDialogPane());
            FontUtil.monospacedFamilies().get(60, TimeUnit.SECONDS);
            FxToolkit.run(() -> { });
            FxToolkit.run(() -> {
                final var box = choiceBoxes((Parent) pane.getContent()).stream()
                        .filter(candidate -> "fontFamilyChoiceBox".equals(candidate.getId())).findFirst().orElseThrow();
                assertTrue(box.getItems().size() > 2);
                assertEquals("Not installed", box.getValue());
                ((Button) pane.lookupButton(ButtonType.OK)).fire();
                assertEquals(font, ViewServices.userPreferences().getEditorFont());
            });
        } finally {
            ViewServices.userPreferences().putEditorFont(EditorFont.DEFAULT);
        }
    }

    private static <T> void assertTexts(final ChoiceBox<T> box) {
        final var converter = box.getConverter();
        assertFalse(box.getItems().isEmpty());
        for (final var item : box.getItems()) {
            // A missing text throws an exception
            assertFalse((converter == null ? String.valueOf(item) : converter.toString(item)).isBlank());
        }
    }
}
