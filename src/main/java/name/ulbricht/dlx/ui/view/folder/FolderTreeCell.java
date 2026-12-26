package name.ulbricht.dlx.ui.view.folder;

import java.nio.file.Path;

import javafx.scene.control.TreeCell;

/// A tree cell that displays the name of a folder or file.
final class FolderTreeCell extends TreeCell<Path> {

    /// Creates a new instance.
    FolderTreeCell() {
    }

    @Override
    protected void updateItem(final Path item, final boolean empty) {
        super.updateItem(item, empty);
        setText(empty || item == null ? null : FolderItem.nameOf(item));
    }
}
