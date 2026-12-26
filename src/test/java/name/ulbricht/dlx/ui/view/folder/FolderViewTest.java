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

import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.Scene;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.dlx.io.FolderLinks;
import name.ulbricht.dlx.ui.FxToolkit;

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
        this.view = FxToolkit.call(() -> FolderView.load(this.folder));
        this.view.getViewModel().setReader(Runnable::run);
        this.tree = findTree();
        run(() -> this.folder.set(this.dir));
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
