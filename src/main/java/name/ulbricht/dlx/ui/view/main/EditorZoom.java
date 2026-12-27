package name.ulbricht.dlx.ui.view.main;

import static java.util.Objects.requireNonNull;

import javafx.scene.Node;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.ScrollEvent;
import name.ulbricht.dlx.config.EditorFont;
import name.ulbricht.dlx.config.UserPreferences;

/// Changes the font size of the editors.
final class EditorZoom {

    // The distance of a notch of the mouse wheel in pixels
    private static final double WHEEL_STEP = 40;

    private final UserPreferences userPreferences;
    // How far the wheel was turned with the shortcut key held, not yet enough for a step
    private double distance;

    /// Creates the zoom.
    ///
    /// @param userPreferences the preferences with the font of the editors
    EditorZoom(final UserPreferences userPreferences) {
        this.userPreferences = requireNonNull(userPreferences);
    }

    /// Besides the shortcuts of the menu, the font size follows the number pad, the plus sign of a
    /// keyboard that has it on the key of the equals sign, and the mouse wheel.
    ///
    /// @param root    the node whose keys change the font size
    /// @param editors the node above which the mouse wheel changes the font size
    void install(final Node root, final Node editors) {
        root.addEventHandler(KeyEvent.KEY_PRESSED, this::keyPressed);
        editors.addEventFilter(ScrollEvent.SCROLL, this::scrolled);
    }

    void increase() {
        changeSize(1);
    }

    void decrease() {
        changeSize(-1);
    }

    void reset() {
        this.userPreferences.putEditorFont(
                this.userPreferences.getEditorFont().withSize(EditorFont.DEFAULT.size()));
    }

    private void changeSize(final int difference) {
        final var font = this.userPreferences.getEditorFont();
        this.userPreferences.putEditorFont(font.withSize(font.size() + difference));
    }

    private void keyPressed(final KeyEvent event) {
        if (!event.isShortcutDown() || event.isAltDown()) {
            return;
        }
        switch (event.getCode()) {
            case EQUALS, ADD -> increase();
            case SUBTRACT -> decrease();
            case NUMPAD0 -> reset();
            default -> {
                return;
            }
        }
        event.consume();
    }

    private void scrolled(final ScrollEvent event) {
        if (event.isShortcutDown()) {
            event.consume();
            zoom(event);
        } else {
            this.distance = 0;
        }
    }

    private void zoom(final ScrollEvent event) {
        // After the fingers have left a touchpad, it scrolls on
        if (event.isInertia()) {
            return;
        }
        final var directionChanged = event.getDeltaY() * this.distance < 0;
        this.distance = directionChanged ? event.getDeltaY() : this.distance + event.getDeltaY();
        if (Math.abs(this.distance) >= WHEEL_STEP) {
            changeSize((int) Math.signum(this.distance));
            this.distance = 0;
        }
    }
}
