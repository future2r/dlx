package name.ulbricht.dlx.ui.view.folder;

import static java.util.Objects.requireNonNull;

import java.util.concurrent.Executor;

/// How the items of a tree read their folders: a folder can take a long time to answer, such as on
/// a network drive without a connection, and must not block the user interface meanwhile.
///
/// @param reader     runs the reading of folders
/// @param uiExecutor runs the changes of the tree
/// @param onChanged  called on the UI thread after items were added or removed
record FolderAccess(Executor reader, Executor uiExecutor, Runnable onChanged) {

    /// Creates the record and validates the components.
    FolderAccess {
        requireNonNull(reader);
        requireNonNull(uiExecutor);
        requireNonNull(onChanged);
    }
}
