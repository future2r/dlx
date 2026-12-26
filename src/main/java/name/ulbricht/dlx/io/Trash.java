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

    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");

    /// Tells whether [#delete] moves a file or folder to the trash. It does not without a trash, such as
    /// on a network drive, nor for a link, whose target stays.
    ///
    /// @param path the path of the file or folder
    /// @return whether the user can restore it
    public static boolean accepts(final Path path) {
        try {
            return isAvailable(path) && !isLink(readAttributes(path));
        } catch (IOException _) {
            return false;
        }
    }

    private static boolean isAvailable(final Path path) {
        return Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH)
                && (!WINDOWS || hasRecycleBin(path.toAbsolutePath().getRoot()));
    }

    /// {@return whether a drive of Windows has a recycle bin} Without one, Windows deletes permanently
    /// and reports that as a success.
    ///
    /// @param drive the root folder of the drive
    static boolean hasRecycleBin(final Path drive) {
        return Files.isDirectory(drive.resolve("$Recycle.Bin"));
    }

    private static BasicFileAttributes readAttributes(final Path path) throws IOException {
        return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }

    private static boolean isLink(final BasicFileAttributes attributes) {
        // A junction on Windows is not a symbolic link, but something other
        return attributes.isSymbolicLink() || attributes.isOther();
    }

    /// Moves a file or an empty folder to the trash, or deletes it permanently if the trash does not
    /// accept it.
    ///
    /// @param path the path of the file or folder
    /// @throws IOException if the folder is not empty or an I/O error occurs
    public static void delete(final Path path) throws IOException {
        requireNonNull(path);

        final var attributes = readAttributes(path);
        if (isLink(attributes) || !isAvailable(path)) {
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
