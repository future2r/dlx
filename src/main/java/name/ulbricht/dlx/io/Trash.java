package name.ulbricht.dlx.io;

import static java.util.Objects.requireNonNull;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/// Deletes files and folders so that the user can restore them, if the system has a trash.
public final class Trash {

    /// {@return whether the system has a trash}
    public static boolean isAvailable() {
        return Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH);
    }

    /// Moves a file or an empty folder to the trash. Without a trash it is deleted permanently, and so
    /// is a link, whose target stays.
    ///
    /// @param path the path of the file or folder
    /// @throws IOException if the folder is not empty or an I/O error occurs
    public static void delete(final Path path) throws IOException {
        requireNonNull(path);

        final var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        // A junction on Windows is not a symbolic link, but something other
        if (attributes.isSymbolicLink() || attributes.isOther() || !isAvailable()) {
            Files.delete(path);
            return;
        }
        if (attributes.isDirectory() && !isEmpty(path)) {
            throw new DirectoryNotEmptyException(path.toString());
        }
        if (!Desktop.getDesktop().moveToTrash(path.toFile())) {
            throw new IOException(path.toString());
        }
    }

    private static boolean isEmpty(final Path folder) throws IOException {
        try (var entries = Files.newDirectoryStream(folder)) {
            return !entries.iterator().hasNext();
        }
    }

    private Trash() {
        // Private constructor to prevent instantiation.
    }
}
