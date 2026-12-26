package name.ulbricht.dlx.io;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

/// Utility class for creating, renaming and deleting the files and folders of a program.
public final class SourceFolder {

    // Together the attempts take about two seconds
    private static final int RENAME_ATTEMPTS = 14;

    /// Turns a text into the name of a source file. A missing extension is added.
    ///
    /// @param text      the text the user entered
    /// @param extension the extension to add, with the dot
    /// @return the name, or empty if the text is not a valid name
    public static Optional<String> toFileName(final String text, final String extension) {
        requireNonNull(extension);
        return toFolderName(text)
                .map(name -> SourceFile.isSourceFile(Path.of(name)) ? name : name + extension);
    }

    /// Turns a text into the name of a folder. Names that begin with a dot are not valid, because
    /// they belong to hidden folders.
    ///
    /// @param text the text the user entered
    /// @return the name, or empty if the text is not a valid name
    public static Optional<String> toFolderName(final String text) {
        final var name = text.strip();
        // Windows removes a dot at the end without a message
        if (name.isEmpty() || name.startsWith(".") || name.endsWith(".")) {
            return Optional.empty();
        }
        try {
            final var path = Path.of(name);
            return path.getRoot() == null && path.getNameCount() == 1 && path.toString().equals(name)
                    ? Optional.of(name) : Optional.empty();
        } catch (InvalidPathException _) {
            return Optional.empty();
        }
    }

    /// Returns the canonical place of a file or folder. Unlike [SourceFile#canonicalPath], it does
    /// not follow the entry itself if that is a link.
    ///
    /// @param path the path of a file or folder, not the root of a drive
    /// @return its name in the canonical path of its folder
    public static Path locationOf(final Path path) {
        final var absolute = path.toAbsolutePath().normalize();
        return SourceFile.canonicalPath(absolute.getParent()).resolve(absolute.getFileName());
    }

    /// Renames a file or folder. An existing file or folder is never replaced. Windows denies
    /// renaming a folder while something in it is being read, also by this application, so it is
    /// tried several times.
    ///
    /// @param source the current path
    /// @param target the new path in the same folder
    /// @throws IOException if the target exists already or an I/O error occurs
    public static void rename(final Path source, final Path target) throws IOException {
        requireNonNull(source);
        requireNonNull(target);

        if (!isCaseChange(source, target)) {
            move(source, target);
            return;
        }
        // Java does nothing if both names mean the same file
        final var temporary = source.resolveSibling(UUID.randomUUID().toString());
        move(source, temporary);
        try {
            move(temporary, target);
        } catch (final IOException ex) {
            move(temporary, source);
            throw ex;
        }
    }

    private static void move(final Path source, final Path target) throws IOException {
        SourceFile.retryWhileDenied(RENAME_ATTEMPTS, () -> Files.move(source, target));
    }

    private static boolean isCaseChange(final Path source, final Path target) throws IOException {
        final var oldName = source.getFileName().toString();
        final var newName = target.getFileName().toString();
        return !oldName.equals(newName) && oldName.equalsIgnoreCase(newName)
                && Files.exists(target) && Files.isSameFile(source, target);
    }

    private SourceFolder() {
        // Private constructor to prevent instantiation.
    }
}
