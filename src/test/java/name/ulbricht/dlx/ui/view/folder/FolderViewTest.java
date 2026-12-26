package name.ulbricht.dlx.ui.view.folder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.DialogPane;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.dlx.io.FolderLinks;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.i18n.Messages;

@DisplayName("Folder view")
final class FolderViewTest {

    @TempDir
    private Path dir;
    private final SimpleObjectProperty<Path> folder = new SimpleObjectProperty<>();
    private FolderView view;
    private TreeView<Path> tree;

    @BeforeEach
    void setUp() throws Exception {
        for (final var name : new String[] { "b.s", "A.ASM", "notes.txt", ".git/config.s", "lib/part.s", "Data/x.s" }) {
            create(name);
        }
        this.view = FxToolkit.call(() -> FolderView.load(this.folder, new DiskActions()));
        this.view.getViewModel().setReader(Runnable::run);
        this.tree = findTree();
        run(() -> this.folder.set(this.dir));
    }

    /// Changes the disk without any editors.
    private static final class DiskActions implements FolderActions {

        @Override
        public void createFile(final Path file) throws IOException {
            Files.createFile(file);
        }

        @Override
        public void createFolder(final Path folder) throws IOException {
            Files.createDirectory(folder);
        }

        @Override
        public void rename(final Path source, final Path target) throws IOException {
            Files.move(source, target);
        }

        @Override
        public boolean movesToTrash(final Path path) {
            return false;
        }

        @Override
        public void delete(final Path path) throws IOException {
            Files.delete(path);
        }
    }

    /// Selects an item, chooses an entry of the context menu and answers the dialogs that follow.
    private void choose(final TreeItem<Path> item, final String key, final String... answers) throws Exception {
        run(() -> {
            if (this.view.getRoot().getScene() == null) {
                new Stage().setScene(new Scene(this.view.getRoot()));
            }
            this.tree.getSelectionModel().select(item);
            answerDialogs(List.of(answers));
            menuItem(key).fire();
        });
    }

    private MenuItem menuItem(final String key) {
        return this.tree.getContextMenu().getItems().stream()
                .filter(item -> Messages.getString(key).equals(item.getText())).findFirst().orElseThrow();
    }

    /// Enters a name, or presses the button with the text "OK" or "Cancel" of a message.
    private static void answerDialogs(final List<String> answers) {
        if (answers.isEmpty()) {
            return;
        }
        Platform.runLater(() -> {
            // The next dialog opens while the button of this one is still being handled
            answerDialogs(answers.subList(1, answers.size()));
            final var pane = (DialogPane) Window.getWindows().getLast().getScene().getRoot();
            if (pane.lookup(".text-field") instanceof final TextField field) {
                field.setText(answers.getFirst());
            }
            final var data = "Cancel".equals(answers.getFirst()) ? ButtonData.CANCEL_CLOSE : ButtonData.OK_DONE;
            final var type = pane.getButtonTypes().stream().filter(button -> button.getButtonData() == data)
                    .findFirst().orElseThrow();
            ((Button) pane.lookupButton(type)).fire();
        });
    }

    @Test
    @DisplayName("a new file gets the extension, is selected and opened")
    void newFile() throws Exception {
        final var opened = new ArrayList<Path>();
        run(() -> this.view.setOnOpenFile(opened::add));

        choose(child("lib"), "folder.newFile.text", "first");
        assertEquals(List.of("first.s", "part.s"), names(child("lib")));
        // Next to the selected file
        choose(child("lib").getChildren().getFirst(), "folder.newFile.text", "second");

        final var lib = this.dir.resolve("lib");
        assertEquals(List.of(lib.resolve("first.s"), lib.resolve("second.s")), opened);
        assertEquals(lib.resolve("second.s"), this.tree.getSelectionModel().getSelectedItem().getValue());
    }

    @Test
    @DisplayName("a new folder is created in the shown folder if nothing is selected")
    void newFolder() throws Exception {
        choose(null, "folder.newFolder.text", "new");

        assertEquals(List.of("Data", "lib", "new", "A.ASM", "b.s"), names(this.tree.getRoot()));
    }

    @Test
    @DisplayName("a renamed file keeps its kind of extension and stays selected")
    void rename() throws Exception {
        choose(child("A.ASM"), "folder.rename.text", "z");

        assertEquals(List.of("Data", "lib", "b.s", "z.ASM"), names(this.tree.getRoot()));
        assertSame(child("z.ASM"), this.tree.getSelectionModel().getSelectedItem());
    }

    @Test
    @DisplayName("an existing name is reported in a message")
    void renameToExisting() throws Exception {
        choose(child("A.ASM"), "folder.rename.text", "b.s", "OK");

        assertEquals(List.of("Data", "lib", "A.ASM", "b.s"), names(this.tree.getRoot()));
    }

    @Test
    @DisplayName("a file is deleted only after a question, a folder only if it is empty")
    void delete() throws Exception {
        choose(child("b.s"), "folder.delete.text", "Cancel");
        assertTrue(Files.exists(this.dir.resolve("b.s")));

        choose(child("b.s"), "folder.delete.text", "OK");
        choose(child("lib"), "folder.delete.text", "OK", "OK");

        assertEquals(List.of("Data", "lib", "A.ASM"), names(this.tree.getRoot()));
        assertTrue(Files.exists(this.dir.resolve("lib/part.s")));
    }

    @Test
    @DisplayName("the shown folder itself cannot be renamed or deleted")
    void rootItem() throws Exception {
        for (final var key : List.of("folder.rename.text", "folder.delete.text")) {
            assertTrue(menuItem(key).isDisable());
            run(() -> this.tree.getSelectionModel().select(child("lib")));
            assertFalse(menuItem(key).isDisable());
            run(() -> this.tree.getSelectionModel().select(this.tree.getRoot()));
            assertTrue(menuItem(key).isDisable());
        }
    }

    /// Runs an action and waits until the folders are read and the tree is up to date.
    private static void run(final Runnable action) throws Exception {
        FxToolkit.run(action);
        for (var i = 0; i < 5; i++) {
            FxToolkit.run(() -> { });
        }
    }

    @Test
    @DisplayName("shows folders before source files, without other and hidden ones")
    void content() {
        assertEquals(List.of("Data", "lib", "A.ASM", "b.s"), names(this.tree.getRoot()));
        assertEquals(this.dir.toString(), this.view.descriptionProperty().get());
    }

    @Test
    @DisplayName("follows the disk and keeps the expanded folders and the selection")
    void refresh() throws Exception {
        run(() -> {
            child("lib").setExpanded(true);
            this.tree.getSelectionModel().select(child("b.s"));
        });
        final var lib = child("lib");
        create("a0.s");
        create("lib/other.s");
        Files.delete(this.dir.resolve("A.ASM"));

        run(this.view.getViewModel()::refresh);

        assertEquals(List.of("Data", "lib", "a0.s", "b.s"), names(this.tree.getRoot()));
        assertSame(lib, child("lib"));
        assertEquals(List.of("other.s", "part.s"), names(lib));
        assertSame(child("b.s"), this.tree.getSelectionModel().getSelectedItem());
    }

    @Test
    @DisplayName("the arrow keys continue from the selected file after files were added")
    void focusAfterRefresh() throws Exception {
        run(() -> this.tree.getSelectionModel().select(child("A.ASM")));
        for (final var name : new String[] { "a0/x.s", "a1/x.s", "a2/x.s" }) {
            create(name);
        }

        run(this.view.getViewModel()::refresh);

        assertSame(child("A.ASM"), this.tree.getSelectionModel().getSelectedItem());
        assertEquals(this.tree.getSelectionModel().getSelectedIndex(), this.tree.getFocusModel().getFocusedIndex());
    }

    @Test
    @DisplayName("a folder out of reach keeps its content and is up to date when it is back")
    void outOfReach() throws Exception {
        final var drive = Files.createDirectory(this.dir.resolve("drive"));
        create("drive/src/a.s");
        create("drive/src/sub/b.s");
        run(() -> this.folder.set(drive.resolve("src")));
        run(() -> child("sub").setExpanded(true));
        final var sub = child("sub");
        final var away = Files.move(drive, this.dir.resolve("away"));

        run(this.view.getViewModel()::refresh);
        assertEquals(List.of("sub", "a.s"), names(this.tree.getRoot()));

        Files.move(away, drive);
        create("drive/src/sub/c.s");
        run(this.view.getViewModel()::refresh);
        assertSame(sub, child("sub"));
        assertEquals(List.of("b.s", "c.s"), names(sub));
    }

    @Test
    @DisplayName("a deleted folder is empty although it was shown before")
    void deleted() throws Exception {
        run(() -> this.folder.set(this.dir.resolve("lib")));
        Files.delete(this.dir.resolve("lib/part.s"));
        Files.delete(this.dir.resolve("lib"));

        run(this.view.getViewModel()::refresh);

        assertEquals(List.of(), names(this.tree.getRoot()));
    }

    @Test
    @DisplayName("a folder that does not answer blocks nothing and is read once more afterwards")
    void slowFolder() throws Exception {
        final var waiting = new ArrayList<Runnable>();
        this.view.getViewModel().setReader(waiting::add);
        run(() -> this.folder.set(this.dir.resolve("lib")));
        run(this.view.getViewModel()::refresh);
        run(this.view.getViewModel()::refresh);
        assertEquals(1, waiting.size());
        assertEquals(List.of(), names(this.tree.getRoot()));

        run(waiting.getFirst());
        assertEquals(List.of("part.s"), names(this.tree.getRoot()));
        assertEquals(2, waiting.size());
        run(waiting.getLast());
        assertEquals(2, waiting.size());
    }

    @Test
    @DisplayName("a link to a parent folder is left out, another one is shown")
    void links() throws Exception {
        FolderLinks.create(this.dir.resolve("lib/up"), this.dir);
        FolderLinks.create(this.dir.resolve("lib/data"), this.dir.resolve("Data"));

        run(() -> child("lib").setExpanded(true));

        assertEquals(List.of("data", "part.s"), names(child("lib")));
    }

    @Test
    @DisplayName("the key that expands everything in a tree does nothing")
    void expandAllKey() throws Exception {
        run(() -> {
            // The skin, which CSS creates, handles the keys
            new Scene(this.view.getRoot()).getRoot().applyCss();
            this.tree.getSelectionModel().select(0);
            this.tree.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "*", "*", KeyCode.MULTIPLY,
                    false, false, false, false));
        });

        assertFalse(child("lib").isExpanded());
    }

    @Test
    @DisplayName("a collapsed folder is read when it is expanded")
    void expand() throws Exception {
        final var lib = child("lib");
        assertEquals(List.of(), names(lib));
        create("lib/late.s");

        run(() -> lib.setExpanded(true));

        assertEquals(List.of("late.s", "part.s"), names(lib));
    }

    @Test
    @DisplayName("a file that became a folder or changed only the case of its name is replaced")
    void replaced() throws Exception {
        // Moving it directly does nothing on Windows, where both names mean the same file
        Files.move(Files.move(this.dir.resolve("b.s"), this.dir.resolve("other")), this.dir.resolve("B.s"));
        Files.delete(this.dir.resolve("A.ASM"));
        Files.createDirectory(this.dir.resolve("A.ASM"));

        run(this.view.getViewModel()::refresh);

        assertEquals(List.of("A.ASM", "Data", "lib", "B.s"), names(this.tree.getRoot()));
    }

    @Test
    @DisplayName("the enter key opens a file, but not a folder")
    void open() throws Exception {
        final var opened = new ArrayList<Path>();
        run(() -> {
            this.view.setOnOpenFile(opened::add);
            for (final var name : new String[] { "lib", "b.s" }) {
                this.tree.getSelectionModel().select(child(name));
                this.tree.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                        false, false, false, false));
            }
        });

        assertEquals(List.of(this.dir.resolve("b.s")), opened);
    }

    @Test
    @DisplayName("a double click on the name of a file opens it")
    void doubleClick() throws Exception {
        final var opened = new ArrayList<Path>();
        run(() -> {
            this.view.setOnOpenFile(opened::add);
            final var root = new Scene(this.view.getRoot(), 200, 400).getRoot();
            root.applyCss();
            root.layout();
            for (final var clicks : new int[] { 1, 2 }) {
                final var cell = root.lookupAll(".tree-cell").stream().map(TreeCell.class::cast)
                        .filter(c -> "b.s".equals(c.getText())).findFirst().orElseThrow();
                cell.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, clicks,
                        false, false, false, false, true, false, false, true, false, true, null));
            }
        });

        assertEquals(List.of(this.dir.resolve("b.s")), opened);
    }

    @Test
    @DisplayName("a deleted folder is empty; the view follows another folder until it is disposed")
    void otherFolder() throws Exception {
        run(() -> this.folder.set(this.dir.resolve("missing")));
        assertTrue(names(this.tree.getRoot()).isEmpty());

        run(() -> this.folder.set(null));
        assertNull(this.tree.getRoot());

        run(() -> {
            this.view.dispose();
            this.folder.set(this.dir);
        });
        assertNull(this.tree.getRoot());
    }

    private void create(final String name) throws IOException {
        final var file = this.dir.resolve(name);
        Files.createDirectories(file.getParent());
        Files.createFile(file);
    }

    @SuppressWarnings("unchecked")
    private TreeView<Path> findTree() {
        return (TreeView<Path>) this.view.getRoot().lookup("#folderTreeView");
    }

    private TreeItem<Path> child(final String name) {
        return this.tree.getRoot().getChildren().stream()
                .filter(item -> name.equals(item.getValue().getFileName().toString())).findFirst().orElseThrow();
    }

    private static List<String> names(final TreeItem<Path> item) {
        return item.getChildren().stream().map(child -> child.getValue().getFileName().toString()).toList();
    }
}
