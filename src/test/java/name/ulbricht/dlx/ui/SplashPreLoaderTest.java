package name.ulbricht.dlx.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.application.Preloader.ProgressNotification;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.stage.Stage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/// Checks the splash screen without opening a window.
@DisplayName("Splash screen")
final class SplashPreLoaderTest {

    @Nested
    @DisplayName("Window")
    final class Window {

        @Test
        @DisplayName("Stays until the application is shown")
        void staysUntilTheApplicationIsShown() throws Exception {
            FxToolkit.run(() -> {
                final var stage = new Stage();
                final var preloader = new SplashPreLoader();
                preloader.start(stage);
                assertTrue(stage.isShowing());

                preloader.handleApplicationNotification(new ProgressNotification(1));
                assertTrue(stage.isShowing());

                preloader.handleApplicationNotification(new AppShownNotification());
                assertFalse(stage.isShowing());
            });
        }

        @Test
        @DisplayName("Does not cover other programs")
        void doesNotCoverOtherPrograms() throws Exception {
            FxToolkit.run(() -> {
                final var stage = new Stage();
                new SplashPreLoader().start(stage);
                assertFalse(stage.isAlwaysOnTop());
                stage.hide();
            });
        }
    }

    @Nested
    @DisplayName("Picture")
    final class Picture {

        @Test
        @DisplayName("Highlights one cycle of the pipeline")
        void highlightsOneCycleOfThePipeline() throws Exception {
            final var image = FxToolkit.call(() -> new Scene(new SplashPicture()).snapshot(null));
            assertEquals(SplashPicture.WIDTH, image.getWidth());
            assertEquals(SplashPicture.HEIGHT, image.getHeight());
            // Above the names of the first and the last stage of the first instruction
            assertEquals(Color.web("#3A3A3A"), image.getPixelReader().getColor(67, 134));
            assertEquals(Color.web("#FF6A00"), image.getPixelReader().getColor(307, 134));
        }

        @Test
        @DisplayName("Shows the version of the application")
        void showsTheVersionOfTheApplication() throws Exception {
            final var version = SplashPicture.class.getModule().getDescriptor().rawVersion().orElseThrow();
            final var shown = FxToolkit.call(() -> new SplashPicture().getChildren().stream()
                    .filter(Text.class::isInstance)
                    .map(node -> ((Text) node).getText())
                    .toList());
            assertEquals(1, shown.size());
            assertTrue(shown.getFirst().endsWith(version), shown::toString);
        }
    }
}
