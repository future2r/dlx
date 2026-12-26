package name.ulbricht.dlx.ui.view.search;

import javafx.scene.control.TreeCell;
import name.ulbricht.dlx.ui.i18n.Messages;

/// A tree cell that displays a file with the number of its matches or a match with its line.
final class SearchTreeCell extends TreeCell<SearchItem> {

    /// Creates a new instance.
    SearchTreeCell() {
    }

    @Override
    protected void updateItem(final SearchItem item, final boolean empty) {
        super.updateItem(item, empty);

        if (empty || item == null) {
            setText(null);
        } else if (item.match() == null) {
            setText(Messages.getString("search.file.pattern").formatted(item.result().name(),
                    item.result().matches().size()));
        } else {
            setText(Messages.getString("search.match.pattern").formatted(item.match().position().displayLine(),
                    item.match().line()));
        }
    }
}
