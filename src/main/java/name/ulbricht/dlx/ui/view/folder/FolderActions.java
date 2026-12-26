package name.ulbricht.dlx.ui.view.folder;

import java.io.IOException;
import java.nio.file.Path;

/// Changes files and folders on behalf of the folder view, so that open editors can follow.
public interface FolderActions {

    /// Creates an empty file.
    ///
    /// @param file the path of the new file
    /// @throws IOException if the file exists already or an I/O error occurs
    void createFile(Path file) throws IOException;

    /// Creates an empty folder.
    ///
    /// @param folder the path of the new folder
    /// @throws IOException if the folder exists already or an I/O error occurs
    void createFolder(Path folder) throws IOException;

    /// Renames a file or folder.
    ///
    /// @param source the current path
    /// @param target the new path in the same folder
    /// @throws IOException if the target exists already or an I/O error occurs
    void rename(Path source, Path target) throws IOException;

    /// Tells whether [#delete] moves a file or folder to the trash instead of deleting it permanently.
    ///
    /// @param path the path of the file or folder
    /// @return whether the user can restore it
    boolean movesToTrash(Path path);

    /// Deletes a file or an empty folder.
    ///
    /// @param path the path of the file or folder
    /// @throws IOException if the folder is not empty or an I/O error occurs
    void delete(Path path) throws IOException;
}
