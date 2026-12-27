package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.ListView;
import javafx.scene.control.Tab;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Window;

import jfx.incubator.scene.control.richtext.CodeArea;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.folder.FolderView;
import name.ulbricht.dlx.ui.view.search.SearchView;

@DisplayName("Open folder")
final class OpenFolderTest extends MainWindowTestBase {

    @Test
    @DisplayName("an opened folder is shown, gets saved files and is shown again after a restart")
    void folder() throws Exception {
        final var window = open("main.s", ".text\n");
        assertTrue(folderView(window).isEmpty());
        try {
            FxToolkit.run(() -> window.controller().openFolder(dir()));
            final var root = folderView(window).orElseThrow().getViewModel().getRoot();
            MainWindow.waitUntil(() -> Boolean.valueOf(root.getChildren().size() == 1));

            FxToolkit.run(() -> window.controller().getEditorTabs().saveAs(editor(window), dir().resolve("new.s")));
            MainWindow.waitUntil(() -> Boolean.valueOf(root.getChildren().size() == 2));

            final var restarted = folderView(open("main.s", ".text\n")).orElseThrow().getViewModel().getRoot();
            MainWindow.waitUntil(() -> Boolean.valueOf(restarted.getChildren().size() == 2));
        } finally {
            ViewServices.userPreferences().putFolder(null);
        }
    }

    @Test
    @DisplayName("open editors follow a renamed folder and keep their unsaved changes")
    void renameFolder() throws Exception {
        final var lib = Files.createDirectory(dir().resolve("lib"));
        final var window = open("lib/part.s", ".text\n");
        edit(window);

        FxToolkit.call(() -> {
            window.controller().getEditorTabs().getFolderActions().rename(lib, dir().resolve("other"));
            assertEquals(dir().resolve("other/part.s"), editor(window).getViewModel().getFile());
            assertTrue(editor(window).getViewModel().isDirty());
            return null;
        });
        window.fire(SAVE);

        assertEquals(CHANGED, Files.readString(dir().resolve("other/part.s")));
        assertFalse(Files.exists(lib));
        assertEquals(dir().resolve("other/part.s"), ViewServices.userPreferences().getRecentFiles().getFirst());
    }

    @Test
    @DisplayName("the source of a deleted file stays in its editor, and no other file gets its name")
    void deleteOpenFile() throws Exception {
        final var window = open("main.s", ".text\n");
        final var main = dir().resolve("main.s");
        final var other = Files.writeString(dir().resolve("other.s"), "; other\n");

        FxToolkit.call(() -> {
            window.controller().getEditorTabs().getFolderActions().delete(main);
            return null;
        });
        MainWindow.waitUntil(() -> Boolean.valueOf(editor(window).getViewModel().isDirty()));

        FxToolkit.run(() -> {
            final var actions = window.controller().getEditorTabs().getFolderActions();
            assertEquals(".text\n", editor(window).getViewModel().getSource());
            assertThrows(FileAlreadyExistsException.class, () -> actions.rename(other, main));
            assertThrows(FileAlreadyExistsException.class, () -> actions.createFile(main));
        });
        assertTrue(Files.exists(other));
        assertFalse(Files.exists(main));
    }

    @Test
    @DisplayName("the search finds unsaved text and shows a match in its editor, which is opened if necessary")
    void findInFiles() throws Exception {
        Files.writeString(dir().resolve("part.s"), ".text\nadd r1, r2, r3\n");
        final var window = open("main.s", ".text\n");
        try {
            FxToolkit.run(() -> {
                window.controller().openFolder(dir());
                type(editor(window), "\n  add r4, r5, r6\n");
            });
            window.fire("main.menu.file.new.text");
            FxToolkit.run(() -> type(editor(window), "add r7, r8, r9\n"));
            window.fire("main.menu.edit.findInFiles.text");

            final var root = view(window, SearchView.class).getRoot();
            final var query = (TextField) root.lookup("#queryField");
            final var tree = (TreeView<?>) root.lookup("#searchTreeView");
            FxToolkit.run(() -> {
                query.setText("add r");
                query.fireEvent(new ActionEvent());
            });
            MainWindow.waitUntil(() -> Boolean.valueOf(tree.getRoot().getChildren().size() == 3));

            final var names = List.of("main.s", "part.s", FxToolkit.call(() -> editor(window).getName()));
            final var lines = List.of(1, 1, 0);
            for (var i = 0; i < names.size(); i++) {
                final var file = i;
                FxToolkit.run(() -> {
                    select(tree, file);
                    tree.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false,
                            false));
                    assertEquals(names.get(file), editor(window).getName());
                    final var codeArea = (CodeArea) editor(window).getRoot().lookup("#sourceCodeArea");
                    final var selection = codeArea.getSelection();
                    assertEquals(lines.get(file), selection.getMin().index());
                    assertEquals("add r", codeArea.getPlainText(selection.getMin().index())
                            .substring(selection.getMin().offset(), selection.getMax().offset()));
                });
            }

            // The text can have become shorter since the search
            FxToolkit.run(() -> {
                type(editor(window), "a");
                select(tree, 2);
                tree.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            });
        } finally {
            ViewServices.userPreferences().putFolder(null);
        }
    }

    @Test
    @DisplayName("quick open shows the files of the open folder and opens the selected one")
    void quickOpen() throws Exception {
        Files.createDirectories(dir().resolve("lib"));
        Files.writeString(dir().resolve("lib/part.s"), ".text\n");
        final var window = open("main.s", ".text\n");
        try {
            FxToolkit.run(() -> window.controller().openFolder(dir()));
            Platform.runLater(() -> window.menuItem("main.menu.file.quickOpen.text").fire());
            MainWindow.waitUntil(() -> Boolean.valueOf(quickOpenList() != null));
            FxToolkit.run(() -> ((TextField) quickOpenList().getScene().lookup("#queryField")).setText("par"));
            MainWindow.waitUntil(() -> Boolean.valueOf(quickOpenList().getItems().size() == 1));
            FxToolkit.run(() -> quickOpenList().fireEvent(
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false)));

            MainWindow.waitUntil(() -> Boolean.valueOf("part.s".equals(editor(window).getName())));
        } finally {
            ViewServices.userPreferences().putFolder(null);
        }
    }

    private static Optional<FolderView> folderView(final MainWindow window) {
        return window.tabs().map(Tab::getUserData).filter(FolderView.class::isInstance).map(FolderView.class::cast)
                .findFirst();
    }

    private static ListView<?> quickOpenList() {
        return Window.getWindows().stream()
                .map(shown -> (ListView<?>) shown.getScene().lookup("#filesListView"))
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static <T> void select(final TreeView<T> tree, final int file) {
        tree.getSelectionModel().select(tree.getRoot().getChildren().get(file).getChildren().getFirst());
    }
}
