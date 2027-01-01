package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.List;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.Tab;
import javafx.stage.WindowEvent;

import jfx.incubator.scene.control.richtext.CodeArea;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.problems.ProblemsView;

@DisplayName("Main controller")
final class MainControllerTest extends MainWindowTestBase {

    @Test
    @DisplayName("the start page is shown without an editor and opens files")
    void startPage() throws Exception {
        final var window = open("my_main.s", ".text\n");
        final var stage = show(window);
        try {
            FxToolkit.run(() -> { });
            final var page = FxToolkit.call(() -> window.scene().lookup("#startRoot"));
            FxToolkit.run(() -> {
                assertFalse(page.isVisible());
                window.menuItem("main.menu.file.close.text").fire();
                assertTrue(page.isVisible());

                assertTrue(links(page, "#examplesBox").stream().anyMatch(link -> "hello.s".equals(link.getText())));
                final var recent = links(page, "#recentFilesBox").getFirst();
                assertEquals("my_main.s", recent.getText());
                recent.fire();
                assertFalse(page.isVisible());
                assertEquals("my_main.s", editor(window).getViewModel().getName());
            });
            FxToolkit.run(() -> { });
            FxToolkit.run(() -> assertInstanceOf(CodeArea.class, window.scene().getFocusOwner()));
        } finally {
            FxToolkit.run(() -> stage.setScene(null));
        }
    }

    @Test
    @DisplayName("an underscore in the name of a recent file is shown")
    void recentFile() throws Exception {
        final var window = open("my_program.s", ".text\n");

        FxToolkit.run(() -> {
            assertFalse(window.recentFile().isMnemonicParsing());
            assertTrue(window.recentFile().getText().endsWith("my_program.s"));
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    @DisplayName("a recent file that cannot be opened is removed only if it does not exist")
    void unreadableRecentFile(final boolean exists) throws Exception {
        final var window = open("main.s", ".text\n");
        final var file = dir().resolve("other.s");
        if (exists) {
            Files.write(file, new byte[] { (byte) 0xFC });
        }
        ViewServices.userPreferences().addRecentFile(file);

        FxToolkit.run(() -> Platform.runLater(() -> window.recentFile().fire()));

        MainWindow.waitUntil(() -> Boolean.valueOf(closeMessage("main.open.error")));
        assertEquals(Boolean.valueOf(exists),
                Boolean.valueOf(ViewServices.userPreferences().getRecentFiles().contains(file)));
    }

    @Test
    @DisplayName("the status bar counts the problems of all editors and shows them")
    void problemsButton() throws Exception {
        final var window = open("main.s", ".text\nadd oops\n");
        window.fire("main.menu.file.new.text");
        FxToolkit.run(() -> {
            final var root = window.scene().getRoot();
            final var problems = (Button) root.lookup("#problemsButton");
            final var count = window.controller().getEditorTabs().getEditors().getFirst().getViewModel()
                    .getDiagnostics().size();
            assertTrue(count > 0);
            assertEquals(Messages.getString("main.problems.pattern").formatted(count), problems.getText());

            window.menuItem("main.menu.view.console.text").fire();
            problems.fire();
            assertTrue(window.tabs().filter(tab -> tab.getUserData() instanceof ProblemsView)
                    .allMatch(Tab::isSelected));

            final var position = (Button) root.lookup("#editPositionButton");
            assertTrue(position.isVisible());
            window.menuItem("main.menu.file.close.text").fire();
            window.menuItem("main.menu.file.close.text").fire();
            assertFalse(position.isVisible());
            assertEquals(Messages.getString("main.problems.pattern").formatted(0), problems.getText());
        });
    }

    @Test
    @DisplayName("only the message of a problem is shortened in a narrow status bar")
    void statusBar() throws Exception {
        final var window = open("main.s", ".text\nadd oops\n");
        FxToolkit.run(() -> { });
        FxToolkit.run(() -> {
            window.menuItem("main.menu.edit.nextProblem.text").fire();
            final var root = window.scene().getRoot();
            root.applyCss();
            root.resize(400, 600);
            root.layout();

            for (final var id : List.of("#statusLabel", "#cyclesLabel", "#programCounterLabel", "#problemsButton",
                    "#editPositionButton")) {
                final var label = (Labeled) root.lookup(id);
                assertTrue(label.getWidth() >= label.prefWidth(-1), id);
            }
            final var problem = (Label) root.lookup("#problemLabel");
            assertFalse(problem.getText().isEmpty());
            assertTrue(problem.getWidth() < problem.prefWidth(-1));
        });
    }

    @Test
    @DisplayName("the window follows a change of the color scheme until it is hidden")
    void colorScheme() throws Exception {
        final var window = open("main.s", ".text\n");
        final var stage = show(window);

        // The automatic theme takes its value from the system, here it is set directly
        FxToolkit.run(() -> window.scene().getPreferences().setColorScheme(ColorScheme.DARK));
        FxToolkit.run(() -> assertTrue(window.scene().getStylesheets().getFirst().endsWith("dark.css")));
        FxToolkit.run(() -> window.scene().getPreferences().setColorScheme(ColorScheme.LIGHT));
        FxToolkit.run(() -> assertTrue(window.scene().getStylesheets().getFirst().endsWith("light.css")));

        FxToolkit.run(() -> {
            window.controller().windowHiding(new WindowEvent(stage, WindowEvent.WINDOW_HIDING));
            window.scene().getPreferences().setColorScheme(ColorScheme.DARK);
            assertTrue(window.scene().getStylesheets().getFirst().endsWith("light.css"));
        });
    }

    @Test
    @DisplayName("changes on the disk are noticed while the window stays in use")
    void watchDisk() throws Exception {
        final var window = open("main.s", ".text\n");
        final var stage = show(window);
        MainWindow.waitUntil(() -> Boolean.valueOf(window.scene().getWindow() == stage));
        FxToolkit.run(() -> { });
        Files.writeString(dir().resolve("main.s"), "; changed\n");
        MainWindow.waitUntil(() -> Boolean.valueOf("; changed\n".equals(editor(window).getViewModel().getSource())));
        FxToolkit.run(() -> window.controller().windowHiding(new WindowEvent(stage, WindowEvent.WINDOW_HIDING)));
    }

    private static List<Hyperlink> links(final Node page, final String box) {
        return ((Parent) page.lookup(box)).getChildrenUnmodifiable().stream().map(Hyperlink.class::cast).toList();
    }
}
