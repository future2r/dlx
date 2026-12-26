package name.ulbricht.dlx.ui.view.folder;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javafx.scene.control.TreeItem;
import name.ulbricht.dlx.io.SourceFile;

/// A folder or a source file in the tree. A folder is read whenever it is expanded, so that large
/// folders cost nothing as long as nobody looks into them.
final class FolderItem extends TreeItem<Path> {

    private static final System.Logger LOG = System.getLogger(FolderItem.class.getName());

    // Without the upper and lower case, but still with a fixed order of names that differ only in it
    private static final Comparator<FolderItem> ORDER = Comparator
            .comparing((final FolderItem item) -> Boolean.valueOf(!item.folder))
            .thenComparing(item -> item.getName().toLowerCase(Locale.ROOT))
            .thenComparing(FolderItem::getName);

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
        return nameOf(getValue());
    }

    /// {@return the name of a folder or file; the root of a drive has only its path}
    ///
    /// @param path the path of the folder or file
    static String nameOf(final Path path) {
        return path.getFileName() == null ? path.toString() : path.getFileName().toString();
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
        final var items = new ArrayList<FolderItem>();
        try (var entries = Files.newDirectoryStream(path)) {
            for (final var entry : entries) {
                final var isFolder = Files.isDirectory(entry);
                if (isFolder ? !isHidden(entry) && !leadsBack(entry, path) : SourceFile.isSourceFile(entry)) {
                    items.add(new FolderItem(entry, isFolder, this.access));
                }
            }
        } catch (final IOException | DirectoryIteratorException ex) {
            LOG.log(System.Logger.Level.DEBUG, "Cannot read the folder " + path, ex);
            return isDeleted(path) ? Optional.of(List.of()) : Optional.empty();
        }
        items.sort(ORDER);
        return Optional.of(items);
    }

    /// {@return whether a folder was deleted. If its parent is missing as well, the whole drive may
    /// be disconnected.}
    private static boolean isDeleted(final Path path) {
        return Files.notExists(path) && path.getParent() != null && Files.isDirectory(path.getParent());
    }

    /// {@return whether an entry is a link to the folder that contains it or to a parent of that
    /// folder, so that its content would never end}
    private static boolean leadsBack(final Path entry, final Path folder) {
        try {
            final var attributes = Files.readAttributes(entry, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            // A junction on Windows is not a symbolic link, but something other
            return (attributes.isSymbolicLink() || attributes.isOther())
                    && folder.toRealPath().startsWith(entry.toRealPath());
        } catch (IOException _) {
            return false;
        }
    }

    private static boolean isHidden(final Path path) {
        try {
            return nameOf(path).startsWith(".") || Files.isHidden(path);
        } catch (IOException _) {
            return false;
        }
    }
}
