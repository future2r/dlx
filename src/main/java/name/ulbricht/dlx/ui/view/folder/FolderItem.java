package name.ulbricht.dlx.ui.view.folder;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javafx.scene.control.TreeItem;
import name.ulbricht.dlx.io.SourceFolder;

/// A folder or a source file in the tree. A folder is read whenever it is expanded, so that large
/// folders cost nothing as long as nobody looks into them.
final class FolderItem extends TreeItem<Path> {

    private static final System.Logger LOG = System.getLogger(FolderItem.class.getName());

    private final boolean folder;
    private final FolderAccess access;
    // Whether the folder is being read, and whether it may have changed since that began
    private boolean reading;
    private boolean outdated;

    /// Creates a collapsed item.
    ///
    /// @param path   the path of the folder or file
    /// @param folder whether it is a folder
    /// @param access how to read the folder
    FolderItem(final Path path, final boolean folder, final FolderAccess access) {
        super(path);
        this.folder = folder;
        this.access = requireNonNull(access);
        expandedProperty().subscribe(this::refresh);
    }

    /// {@return whether this is a folder}
    boolean isFolder() {
        return this.folder;
    }

    /// {@return the name of the folder or file}
    String getName() {
        return SourceFolder.nameOf(getValue());
    }

    /// A folder can be expanded before its content is known.
    @Override
    public boolean isLeaf() {
        return !this.folder;
    }

    /// Reads this folder and the expanded ones in it again. Items of files and folders that still
    /// exist stay the same and keep their state. The tree changes later, when the folder was read.
    void refresh() {
        if (!this.folder || !isExpanded()) {
            return;
        }
        // A folder that does not answer must not collect more and more waiting threads
        if (this.reading) {
            this.outdated = true;
            return;
        }

        this.reading = true;
        this.access.reader().execute(() -> {
            final var current = readFolder();
            this.access.uiExecutor().execute(() -> folderRead(current));
        });
    }

    private void folderRead(final Optional<List<FolderItem>> current) {
        this.reading = false;
        current.ifPresent(this::update);
        if (this.outdated) {
            this.outdated = false;
            refresh();
        }
    }

    private void update(final List<FolderItem> current) {
        final var children = getChildren();
        var changed = children.removeIf(child -> current.stream().noneMatch(item -> isSame(item, child)));
        for (var i = 0; i < current.size(); i++) {
            if (i == children.size() || !isSame(current.get(i), children.get(i))) {
                children.add(i, current.get(i));
                changed = true;
            }
        }
        if (changed) {
            this.access.onChanged().run();
        }

        for (final var child : List.copyOf(children)) {
            ((FolderItem) child).refresh();
        }
    }

    /// Compares the names as text: paths ignore a change from upper to lower case on Windows.
    private static boolean isSame(final FolderItem item, final TreeItem<Path> other) {
        return item.folder == ((FolderItem) other).folder
                && item.getValue().toString().equals(other.getValue().toString());
    }

    /// {@return the current content of this folder, or nothing if it is unknown because the folder
    /// is out of reach}
    private Optional<List<FolderItem>> readFolder() {
        final var path = getValue();
        try {
            return Optional.of(SourceFolder.list(path).stream()
                    .map(entry -> new FolderItem(entry.path(), entry.folder(), this.access)).toList());
        } catch (final IOException ex) {
            LOG.log(System.Logger.Level.DEBUG, "Cannot read the folder " + path, ex);
            return isDeleted(path) ? Optional.of(List.of()) : Optional.empty();
        }
    }

    /// {@return whether a folder was deleted. If its parent is missing as well, the whole drive may
    /// be disconnected.}
    private static boolean isDeleted(final Path path) {
        return Files.notExists(path) && path.getParent() != null && Files.isDirectory(path.getParent());
    }
}
