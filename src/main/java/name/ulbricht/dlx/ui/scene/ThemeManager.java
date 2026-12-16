package name.ulbricht.dlx.ui.scene;

import javafx.application.ColorScheme;
import javafx.scene.Scene;

/// Manages application themes and applies them to scenes.
public final class ThemeManager {

    private static final String LIGHT_STYLESHEET = findStylesheet("light.css");
    private static final String DARK_STYLESHEET = findStylesheet("dark.css");

    private static String findStylesheet(final String cssName) {
        final var cssRoot = "/name/ulbricht/dlx/ui/css/";
        return ThemeManager.class.getResource(cssRoot + cssName).toExternalForm();
    }

    /// Applies the specified theme to the given scene. With [Theme#AUTO], the color
    /// scheme of the scene follows the system from now on.
    ///
    /// @param scene The scene to apply the theme to.
    /// @param theme The theme to apply.
    public static void applyTheme(final Scene scene, final Theme theme) {
        scene.getPreferences().setColorScheme(
            switch (theme) {
                case AUTO -> null; // the value of the platform
                case LIGHT -> ColorScheme.LIGHT;
                case DARK -> ColorScheme.DARK;
            });
        applyStylesheet(scene);
    }

    /// Applies the stylesheet for the current color scheme of the scene. Must be called
    /// whenever the color scheme changes.
    ///
    /// @param scene The scene to apply the stylesheet to.
    public static void applyStylesheet(final Scene scene) {

        // Remove all theme stylesheets
        scene.getStylesheets().removeAll(LIGHT_STYLESHEET, DARK_STYLESHEET);

        // Find the correct theme stylesheet
        final var themeStylesheet = scene.getPreferences().getColorScheme() == ColorScheme.DARK
                ? DARK_STYLESHEET
                : LIGHT_STYLESHEET;

        // Add the theme stylesheet as the first one
        scene.getStylesheets().addFirst(themeStylesheet);

        // Remove all theme stylesheets from root (added to avoid warnings)
        scene.getRoot().getStylesheets().removeAll(LIGHT_STYLESHEET, DARK_STYLESHEET);
    }

    // Private constructor to prevent instantiation
    private ThemeManager() {
    }
}
