package name.ulbricht.dlx.ui.view.main;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Tab;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import jfx.incubator.scene.control.richtext.CodeArea;
import jfx.incubator.scene.control.richtext.TextPos;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.dlx.config.ProcessorSpeed;
import name.ulbricht.dlx.config.Session;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.editor.EditorView;

/// Opens programs in a [MainWindow] and operates them the way a user would.
abstract class MainWindowTestBase {

    static final String SAVE = "main.menu.file.save.text";
    static final String CHANGED = ".text\ntrap 0\n";

    @TempDir
    private Path dir;

    @BeforeEach
    void setUp() {
        ViewServices.userPreferences().putProcessorSpeed(ProcessorSpeed.OFF);
        // The quick open dialog also offers the files of earlier tests
        ViewServices.userPreferences().clearRecentFiles();
    }

    @AfterEach
    void tearDown() {
        ViewServices.userPreferences().putSession(Session.EMPTY);
        ViewServices.userPreferences().putProcessorSpeed(UserPreferences.DEFAULT_PROCESSOR_SPEED);
        ViewServices.userPreferences().putFormatOnSave(false);
    }

    /// {@return the temporary folder of the test, which contains the programs}
    Path dir() {
        return this.dir;
    }

    static int problems(final MainWindow window) {
        return editor(window).getViewModel().getDiagnostics().size();
    }

    static WindowEvent closeRequest(final MainWindow window) {
        final var event = new WindowEvent(new Stage(), WindowEvent.WINDOW_CLOSE_REQUEST);
        window.controller().windowCloseRequest(event);
        return event;
    }

    /// Presses a button of the dialog that the current action opens.
    static void answerDialog(final ButtonBar.ButtonData answer) {
        Platform.runLater(() -> {
            final var dialog = (DialogPane) Window.getWindows().getLast().getScene().getRoot();
            final var type = dialog.getButtonTypes().stream()
                    .filter(button -> button.getButtonData() == answer)
                    .findFirst().orElseThrow();
            ((Button) dialog.lookupButton(type)).fire();
        });
    }

    static void edit(final MainWindow window) throws Exception {
        FxToolkit.run(() -> ((CodeArea) editor(window).getRoot().getChildrenUnmodifiable().getFirst())
                .appendText("trap 0\n"));
    }

    static void type(final EditorView editor, final String source) {
        final var codeArea = (CodeArea) editor.getRoot().lookup("#sourceCodeArea");
        codeArea.replaceText(TextPos.ZERO, codeArea.getDocumentEnd(), source);
    }

    static Stage show(final MainWindow window) throws Exception {
        return FxToolkit.call(() -> {
            final var stage = new Stage();
            stage.setScene(window.scene());
            window.controller().windowShown(new WindowEvent(stage, WindowEvent.WINDOW_SHOWN));
            return stage;
        });
    }

    /// Closes the message that starts with the text of the given key.
    ///
    /// @return whether the message was shown
    static boolean closeMessage(final String key) {
        final var text = Messages.getString(key).replace("%s", "");
        return List.copyOf(Window.getWindows()).stream()
                .filter(shown -> shown.getScene().getRoot() instanceof final DialogPane dialog
                        && dialog.getContentText().startsWith(text))
                .peek(shown -> ((Stage) shown).close())
                .count() > 0;
    }

    MainWindow open(final String fileName, final String source) throws Exception {
        return new MainWindow(Files.writeString(this.dir.resolve(fileName), source));
    }

    /// {@return the selected editor tab}
    static Tab editorTab(final MainWindow window) {
        return window.tabs()
                .filter(tab -> tab.isSelected() && tab.getUserData() instanceof EditorView)
                .findFirst().orElseThrow();
    }

    /// {@return the view of the selected editor tab}
    static EditorView editor(final MainWindow window) {
        return (EditorView) editorTab(window).getUserData();
    }

    static <T> T view(final MainWindow window, final Class<T> type) {
        return window.tabs()
                .map(Tab::getUserData)
                .filter(type::isInstance)
                .map(type::cast)
                .findFirst().orElseThrow();
    }
}
