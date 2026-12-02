package name.ulbricht.dlx.ui.view.main;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.image.WritableImage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.scene.Theme;
import name.ulbricht.dlx.ui.scene.ThemeManager;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.Views;

/// Renders the picture at the top of `README.md` without opening a window:
/// `mvnw test -Dtest=ReadmeScreenshotTest -Dscreenshot=docs/screenshot.png`.
///
/// Goes the way a user would: opens an example program from the recent files, compiles and loads it,
/// and steps through the first cycles, so that the pipeline, the registers and the memory show a
/// program at work.
@EnabledIfSystemProperty(named = "screenshot", matches = ".+")
@DisplayName("README screenshot")
class ReadmeScreenshotTest {

    private static final double WIDTH = 1280;
    private static final double HEIGHT = 800;

    /// The program shown: converts a string to upper case.
    private static final Path PROGRAM = Path.of("assets/examples/uppercase.s");

    /// Cycles to step, enough to fill the pipeline and enter the loop.
    private static final int STEPS = 12;

    @Test
    void renderReadmeScreenshot() throws Exception {
        final var file = Path.of(System.getProperty("screenshot")).toAbsolutePath();
        Files.createDirectories(file.getParent());
        // The texts come from a bundle chosen by the default locale; keep the picture in English
        final var defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            Platform.startup(() -> { });
            ViewServices.userPreferences().addRecentFile(PROGRAM.toAbsolutePath());

            final MainController controller = onFx(() -> Views.loadController(MainView.class));
            final var scene = onFx(() -> {
                final var s = new Scene(controller.getRoot(), WIDTH, HEIGHT);
                ThemeManager.applyTheme(s, Theme.LIGHT);
                return s;
            });

            onFx(() -> {
                menuItems(scene)
                        .filter(item -> item.getUserData() instanceof Path)
                        .findFirst().orElseThrow().fire();
                return null;
            });
            onFx(() -> {
                fire(scene, "main.menu.build.compileAndLoad.text");
                return null;
            });
            for (var step = 0; step < STEPS; step++) {
                onFx(() -> {
                    fire(scene, "main.menu.run.step.text");
                    return null;
                });
                waitUntilIdle(controller);
            }

            final var image = onFx(() -> {
                // The split panes get their children with their skins, which CSS creates
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                showPipeline(scene);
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
    private static void showPipeline(final Scene scene) {
        final var title = Messages.getString("pipeline.title");
        final var pipelineTab = tabPanes(scene.getRoot())
                .flatMap(tabs -> tabs.getTabs().stream())
                .filter(tab -> title.equals(tab.getText()))
                .findFirst().orElseThrow();
        pipelineTab.getTabPane().getSelectionModel().select(pipelineTab);
    }

    /// {@return all tab panes below the given node}
    private static Stream<TabPane> tabPanes(final Parent parent) {
        return parent.getChildrenUnmodifiable().stream().flatMap(child -> {
            final var self = child instanceof TabPane tabs ? Stream.of(tabs) : Stream.<TabPane>empty();
            return child instanceof Parent nested ? Stream.concat(self, tabPanes(nested)) : self;
        });
    }

    /// Fires the menu item with the text of the given key.
    private static void fire(final Scene scene, final String key) {
        final var text = Messages.getString(key);
        menuItems(scene).filter(item -> text.equals(item.getText())).findFirst().orElseThrow().fire();
    }

    /// {@return all items of the menu bar, including those of submenus}
    private static Stream<MenuItem> menuItems(final Scene scene) {
        final var menuBar = (MenuBar) scene.getRoot().lookup(".menu-bar");
        return menuBar.getMenus().stream().flatMap(ReadmeScreenshotTest::flatten);
    }

    private static Stream<MenuItem> flatten(final MenuItem item) {
        return item instanceof Menu menu
                ? Stream.concat(Stream.of(item), menu.getItems().stream().flatMap(ReadmeScreenshotTest::flatten))
                : Stream.of(item);
    }

    /// Waits until the step that runs in the background has finished and its results are shown.
    private static void waitUntilIdle(final MainController controller) throws Exception {
        final var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!onFx(controller::isCanRun)) {
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("Step did not finish");
            }
            Thread.sleep(10);
        }
        // Let the updates the step queued on the application thread run first
        onFx(() -> null);
    }

    private static <T> T onFx(final Callable<T> action) throws Exception {
        final var result = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                result.complete(action.call());
            } catch (final Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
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
