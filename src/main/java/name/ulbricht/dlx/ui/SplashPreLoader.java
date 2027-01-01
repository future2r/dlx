package name.ulbricht.dlx.ui;

import static java.util.Objects.requireNonNull;

import javafx.application.Preloader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.stage.AppIcons;

/// Shows the splash screen until the main window is shown. JavaFX finds this class by the system
/// property `javafx.preloader`, which must be set before the launch.
public final class SplashPreLoader extends Preloader {

    private Stage stage;

    /// Creates a new instance.
    public SplashPreLoader() {
    }

    @Override
    public void start(final Stage primaryStage) {
        this.stage = requireNonNull(primaryStage);

        primaryStage.initStyle(StageStyle.UNDECORATED);
        AppIcons.apply(primaryStage);
        primaryStage.setTitle(Messages.getString("splash.title"));
        // With fractional scaling the window is slightly larger than the picture
        primaryStage.setScene(new Scene(new SplashPicture(), SplashPicture.BACKGROUND));
        primaryStage.centerOnScreen();
        primaryStage.show();
    }

    @Override
    public void handleApplicationNotification(final PreloaderNotification info) {
        if (info instanceof AppShownNotification _) {
            this.stage.hide();
        }
    }
}
