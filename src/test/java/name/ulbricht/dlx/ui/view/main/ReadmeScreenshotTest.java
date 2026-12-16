package name.ulbricht.dlx.ui.view.main;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import javax.imageio.ImageIO;

import javafx.scene.image.WritableImage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.scene.Theme;
import name.ulbricht.dlx.ui.scene.ThemeManager;

/// Renders the picture at the top of `README.md` without opening a window:
/// `mvnw test -Dtest=ReadmeScreenshotTest -Dscreenshot=docs/screenshot.png`.
///
/// Goes the way a user would: opens an example program from the recent files, compiles and loads it,
/// and steps through the first cycles, so that the pipeline, the registers and the memory show a
/// program at work.
@EnabledIfSystemProperty(named = "screenshot", matches = ".+")
@DisplayName("README screenshot")
final class ReadmeScreenshotTest {

    /// The program shown: converts a string to upper case.
    private static final Path PROGRAM = Path.of("assets/examples/uppercase.s");

    /// Cycles to step, enough to fill the pipeline and enter the loop.
    private static final int STEPS = 12;

    @Test
    @DisplayName("render readme screenshot")
    void renderReadmeScreenshot() throws Exception {
        final var file = Path.of(System.getProperty("screenshot")).toAbsolutePath();
        Files.createDirectories(file.getParent());
        // The texts come from a bundle chosen by the default locale; keep the picture in English
        final var defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            final var window = new MainWindow(PROGRAM);
            final var scene = window.scene();
            FxToolkit.run(() -> ThemeManager.applyTheme(scene, Theme.LIGHT));

            window.fire("main.menu.build.compileAndLoad.text");
            for (var step = 0; step < STEPS; step++) {
                window.fire("main.menu.run.step.text");
                MainWindow.waitUntil(window.controller()::isCanRun);
            }

            final var image = FxToolkit.call(() -> {
                showPipeline(window);
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                return scene.snapshot(null);
            });
            write(image, file);
        } finally {
            Locale.setDefault(defaultLocale);
        }
    }

    /// Brings the pipeline view to the front of its side bar.
    private static void showPipeline(final MainWindow window) {
        final var title = Messages.getString("pipeline.title");
        final var pipelineTab = window.tabs()
                .filter(tab -> title.equals(tab.getText()))
                .findFirst().orElseThrow();
        pipelineTab.getTabPane().getSelectionModel().select(pipelineTab);
    }

    private static void write(final WritableImage image, final Path file) throws Exception {
        final var width = (int) image.getWidth();
        final var height = (int) image.getHeight();
        final var buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        final var reader = image.getPixelReader();
        for (var y = 0; y < height; y++) {
            for (var x = 0; x < width; x++) {
                buffered.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(buffered, "png", file.toFile());
    }
}
