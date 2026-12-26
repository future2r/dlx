package name.ulbricht.dlx.ui.view.folder;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.concurrent.Executor;

import javafx.beans.NamedArg;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.control.TreeItem;

/// View model for the folder view. Manages the tree with the source files of a folder.
public final class FolderViewModel {

    private final ReadOnlyObjectWrapper<TreeItem<Path>> root = new ReadOnlyObjectWrapper<>();

    private final Executor uiExecutor;
    private Executor reader = task -> Thread.ofPlatform().daemon().name("folder-reader").start(task);
    private Runnable onChanged = () -> { };

    /// Creates a new instance without a folder.
    ///
    /// @param uiExecutor the executor to use for UI updates, must not be `null`
    public FolderViewModel(@NamedArg("uiExecutor") final Executor uiExecutor) {
        this.uiExecutor = requireNonNull(uiExecutor);
    }

    /// Sets the executor that reads the folders. By default, every folder gets a thread of its own,
    /// so that one that does not answer blocks no other.
    void setReader(final Executor executor) {
        this.reader = requireNonNull(executor);
    }

    /// Sets the action that is called after items were added or removed.
    void setOnChanged(final Runnable action) {
        this.onChanged = requireNonNull(action);
    }

    /// {@return a read-only property with the root item of the tree, or `null` without a folder}
    public ReadOnlyObjectProperty<TreeItem<Path>> rootProperty() {
        return this.root.getReadOnlyProperty();
    }

    /// {@return the root item of the tree, or `null` without a folder}
    public TreeItem<Path> getRoot() {
        return rootProperty().get();
    }

    /// Shows another folder.
    ///
    /// @param folder the folder, or `null` for none
    void setFolder(final Path folder) {
        if (folder == null) {
            this.root.set(null);
            return;
        }
        final var item = new FolderItem(folder, true,
                new FolderAccess(this.reader, this.uiExecutor, this.onChanged));
        item.setExpanded(true);
        this.root.set(item);
    }

    /// Reads the visible folders again, as other programs may have changed them.
    public void refresh() {
        if (getRoot() instanceof final FolderItem item) {
            item.refresh();
        }
    }
}
