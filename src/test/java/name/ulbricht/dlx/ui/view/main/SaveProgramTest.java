package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TableView;
import javafx.stage.Window;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.util.TextComparison.Kind;
import name.ulbricht.dlx.util.TextComparison.Row;

@DisplayName("Saving programs")
final class SaveProgramTest extends MainWindowTestBase {

    @Test
    @DisplayName("a new program is closed without a question until it is edited")
    void newProgram() throws Exception {
        final var window = open("main.s", ".text\n");
        window.fire("main.menu.file.new.text");

        FxToolkit.run(() -> assertFalse(closeRequest(window).isConsumed()));
        assertFalse(window.isEnabled(SAVE));

        edit(window);
        assertTrue(window.isEnabled(SAVE));
    }

    @Test
    @DisplayName("a changed program can be saved")
    void save() throws Exception {
        final var window = open("main.s", ".text\n");
        assertFalse(window.isEnabled(SAVE));

        edit(window);
        assertTrue(window.isEnabled(SAVE));
        window.fire(SAVE);

        assertFalse(window.isEnabled(SAVE));
        assertEquals(CHANGED, Files.readString(dir().resolve("main.s")));
    }

    @Test
    @DisplayName("an unchanged program can be saved under another name")
    void saveAs() throws Exception {
        final var window = open("main.s", ".text\n");
        final var copy = dir().resolve("copy.s");
        assertTrue(window.isEnabled("main.menu.file.saveAs.text"));

        FxToolkit.run(() -> assertTrue(window.controller().getEditorTabs().saveAs(editor(window), copy)));

        assertEquals(".text\n", Files.readString(copy));
        assertEquals(copy, ViewServices.userPreferences().getRecentFiles().getFirst());
    }

    @Test
    @DisplayName("a program is not saved onto a file that is open in another editor")
    void saveAsOpenFile() throws Exception {
        final var window = open("main.s", ".text\n");
        final var main = dir().resolve("main.s");
        window.fire("main.menu.file.new.text");

        FxToolkit.run(() -> {
            answerDialog(ButtonBar.ButtonData.OK_DONE);
            assertFalse(window.controller().getEditorTabs().saveAs(editor(window), main));
            assertNull(editor(window).getViewModel().getFile());
        });

        assertEquals(".text\n", Files.readString(main));
    }

    @ParameterizedTest
    @CsvSource({ "OK_DONE, true", "CANCEL_CLOSE, false" })
    @DisplayName("changes of another program are overwritten only after a question")
    void saveOverForeignChange(final ButtonBar.ButtonData answer, final boolean saves) throws Exception {
        final var window = open("main.s", ".text\n");
        edit(window);
        final var file = Files.writeString(dir().resolve("main.s"), "; foreign\n");

        FxToolkit.run(() -> {
            answerDialog(answer);
            window.menuItem(SAVE).fire();
        });

        assertEquals(saves ? CHANGED : "; foreign\n", Files.readString(file));
        assertEquals(Boolean.valueOf(!saves), Boolean.valueOf(window.isEnabled(SAVE)));
    }

    @ParameterizedTest
    @CsvSource({ "OK_DONE, true", "CANCEL_CLOSE, false" })
    @DisplayName("different line ends are replaced only after a question")
    void saveMixedLineEnds(final ButtonBar.ButtonData answer, final boolean saves) throws Exception {
        final var mixed = ".text\n; line\r\n";
        final var window = open("main.s", mixed);
        edit(window);

        FxToolkit.run(() -> {
            answerDialog(answer);
            window.menuItem(SAVE).fire();
        });

        assertEquals(saves ? ".text\r\n; line\r\ntrap 0\r\n" : mixed, Files.readString(dir().resolve("main.s")));
    }

    @Test
    @DisplayName("a program that cannot be saved stays open and changed")
    void saveFails() throws Exception {
        final var window = open("main.s", ".text\n");
        edit(window);
        // A folder with the name of the file
        Files.delete(dir().resolve("main.s"));
        Files.createDirectory(dir().resolve("main.s"));

        FxToolkit.run(() -> {
            answerDialog(ButtonBar.ButtonData.YES);
            // The error message follows the question
            Platform.runLater(() -> answerDialog(ButtonBar.ButtonData.OK_DONE));
            assertTrue(closeRequest(window).isConsumed());
        });

        assertTrue(window.isEnabled(SAVE));
    }

    @Test
    @DisplayName("unsaved changes are compared with the file")
    void compareWithFile() throws Exception {
        final var window = open("main.s", ".text\n");
        assertFalse(window.isEnabled("main.menu.file.compare.text"));
        show(window);
        edit(window);
        final var rows = new ArrayList<Row>();
        FxToolkit.run(() -> {
            Platform.runLater(() -> {
                final var dialog = (DialogPane) Window.getWindows().getLast().getScene().getRoot();
                ((TableView<?>) dialog.getContent()).getItems().stream().map(Row.class::cast).forEach(rows::add);
                ((Button) dialog.lookupButton(ButtonType.CLOSE)).fire();
            });
            window.menuItem("main.menu.file.compare.text").fire();
        });
        assertEquals(List.of(Kind.EQUAL, Kind.ADDED, Kind.EQUAL), rows.stream().map(Row::kind).toList());
        assertEquals("trap 0", rows.get(1).newLine().text());
    }
}
